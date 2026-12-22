package ci.butiki.commerce.catalog;

import ci.butiki.commerce.catalog.ImportReport.Issue;
import ci.butiki.commerce.catalog.ImportReport.Status;
import ci.butiki.commerce.tenancy.PlanLimits;
import ci.butiki.commerce.tenancy.ShopCountries;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Import de produits par fichier CSV. Même chemin en simulation et en import réel : le fichier est lu et vérifié, comparé
 * aux produits de la boutique (par SKU), puis, pour l'import réel seulement, écrit par groupes. Pas de transaction
 * englobante : chaque groupe a la sienne, et un fichier de 2 000 lignes ne garde pas la base verrouillée.
 */
@Service
class ProductImports {

    private static final Logger log = LoggerFactory.getLogger(ProductImports.class);

    private final ProductImportStore store;
    private final PlanLimits limits;
    private final ShopCountries countries;
    private final ImportImages images;

    ProductImports(ProductImportStore store, PlanLimits limits, ShopCountries countries, ImportImages images) {
        this.store = store;
        this.limits = limits;
        this.countries = countries;
        this.images = images;
    }

    /** Refuse si l'offre de la boutique n'inclut pas l'import (ni pendant l'essai : il suit l'offre Essentiel). */
    void requireFeature(UUID shopId) {
        boolean allowed =
                limits.forShop(shopId).map(PlanLimits.Limits::csvImport).orElse(false);
        if (!allowed) {
            throw ImportRejectedException.featureUnavailable();
        }
    }

    ImportReport run(UUID shopId, byte[] file, boolean dryRun) {
        requireFeature(shopId);
        if (file.length > ImportLimits.MAX_BYTES) {
            throw ImportRejectedException.tooLarge();
        }
        var country = countries.of(shopId);
        Currency currency = country.currency();
        CsvTable table = CsvTable.parse(file);
        ImportPlan plan = ImportPlan.build(table, country.currencyExponent());

        Map<String, UUID> categories = store.categories();
        Map<String, ProductImportStore.Existing> existing = store.existing(plan.products().stream()
                .map(p -> p.sku().toLowerCase(Locale.ROOT))
                .toList());

        var outcomes = new LinkedHashMap<ImportPlan.Product, Status>();
        var toWrite = new ArrayList<ImportPlan.Product>();
        for (ImportPlan.Product product : plan.products()) {
            var found = existing.get(product.sku().toLowerCase(Locale.ROOT));
            Status status = classify(plan, product, found, categories);
            if (status == Status.UNCHANGED && !product.images().isEmpty() && images.available()) {
                status = Status.UPDATED;
            }
            outcomes.put(product, status);
            if (status == Status.CREATED || status == Status.UPDATED) {
                toWrite.add(product);
            }
        }

        long newProducts =
                outcomes.values().stream().filter(s -> s == Status.CREATED).count();
        int remaining = store.remainingProducts();
        if (newProducts > remaining) {
            throw ImportRejectedException.quotaReached(remaining, (int) newProducts);
        }

        Map<String, List<ProductImage>> imported = Map.of();
        if (!images.available()) {
            toWrite.forEach(p -> p.images().forEach(i -> warnImage(plan, i.line(), "image-ignored")));
        } else if (dryRun) {
            // La simulation ne télécharge rien : elle vérifie seulement la forme des adresses.
            toWrite.forEach(p -> p.images().forEach(i -> {
                String code = images.check(i.url());
                if (code != null) {
                    warnImage(plan, i.line(), code);
                }
            }));
        } else {
            // Hors de toute transaction : un téléchargement lent ne garde aucune connexion à la base.
            var result = images.importFor(shopId, toWrite);
            result.problems().forEach(p -> warnImage(plan, p.line(), p.code()));
            imported = result.bySku();
        }

        if (!dryRun) {
            write(plan, toWrite, outcomes, new HashMap<>(categories), currency, imported);
        }
        apply(plan, outcomes);

        var categoriesCreated = new LinkedHashMap<String, String>();
        for (ImportPlan.Product product : toWrite) {
            String name = product.categoryName();
            if (name != null
                    && outcomes.get(product) != Status.ERROR
                    && !categories.containsKey(name.toLowerCase(Locale.ROOT))) {
                categoriesCreated.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
            }
        }
        return report(dryRun, plan, outcomes, new ArrayList<>(categoriesCreated.values()));
    }

    private Status classify(
            ImportPlan plan,
            ImportPlan.Product product,
            ProductImportStore.Existing found,
            Map<String, UUID> categories) {
        UUID categoryId = product.categoryName() == null
                ? null
                : categories.get(product.categoryName().toLowerCase(Locale.ROOT));
        ProductRequest merged = ImportMerge.merge(found == null ? null : found.content(), product, categoryId);
        List<String> invalid = merged.invalidFields();
        if (!invalid.isEmpty()) {
            fail(plan, product, "invalid", "Produit invalide : " + String.join(", ", invalid));
            return Status.ERROR;
        }
        if (found == null) {
            return Status.CREATED;
        }
        if (!found.content().variants().isEmpty() && product.variants().isEmpty()) {
            fail(
                    plan,
                    product,
                    "variants-exist",
                    "Ce produit a des variantes : indiquez-les (colonnes option et valeur) pour le mettre à jour");
            return Status.ERROR;
        }
        boolean categoryKnown = product.categoryName() == null || categoryId != null;
        return categoryKnown && ImportMerge.sameContent(found.content(), merged) ? Status.UNCHANGED : Status.UPDATED;
    }

    private static void warnImage(ImportPlan plan, int line, String code) {
        String message = code.equals("image-ignored")
                ? "Les images ne sont pas importées : ajoutez-les depuis la fiche du produit"
                : ImportImages.message(code);
        plan.line(line).warn(ImportColumn.IMAGE, code, message);
    }

    /** Erreur sur la première ligne du produit ; les autres sont laissées de côté avec lui. */
    private static void fail(ImportPlan plan, ImportPlan.Product product, String code, String message) {
        var first = plan.line(product.ownedLines().getFirst());
        first.error(null, code, message);
        first.status = Status.ERROR;
        for (int number : product.ownedLines().subList(1, product.ownedLines().size())) {
            var line = plan.line(number);
            line.status = Status.SKIPPED;
            line.warn(
                    null, "product-skipped", "Ce produit n'est pas importé : une autre ligne de ce SKU est en erreur");
        }
    }

    private void write(
            ImportPlan plan,
            List<ImportPlan.Product> toWrite,
            Map<ImportPlan.Product, Status> outcomes,
            Map<String, UUID> categories,
            Currency currency,
            Map<String, List<ProductImage>> imported) {
        for (int from = 0; from < toWrite.size(); from += ImportLimits.BATCH_SIZE) {
            var batch = toWrite.subList(from, Math.min(toWrite.size(), from + ImportLimits.BATCH_SIZE));
            try {
                var result = store.write(batch, categories, currency, imported);
                categories.putAll(result.newCategories());
            } catch (RuntimeException e) {
                log.warn("Groupe d'import de {} produits annulé", batch.size(), e);
                for (ImportPlan.Product product : batch) {
                    outcomes.put(product, Status.ERROR);
                    fail(
                            plan,
                            product,
                            "batch-failed",
                            "Ce groupe de produits n'a pas pu être enregistré : relancez l'import, les produits déjà"
                                    + " enregistrés ne seront pas dupliqués");
                }
            }
        }
    }

    /** Reporte sur les lignes le sort de leur produit. */
    private static void apply(ImportPlan plan, Map<ImportPlan.Product, Status> outcomes) {
        outcomes.forEach((product, status) -> {
            if (status == Status.ERROR) {
                return;
            }
            for (int number : product.ownedLines()) {
                plan.line(number).status = status;
            }
        });
    }

    private static ImportReport report(
            boolean dryRun, ImportPlan plan, Map<ImportPlan.Product, Status> outcomes, List<String> categoriesCreated) {
        int created = 0;
        int updated = 0;
        int unchanged = 0;
        for (Status status : outcomes.values()) {
            switch (status) {
                case CREATED -> created++;
                case UPDATED -> updated++;
                case UNCHANGED -> unchanged++;
                default -> {}
            }
        }
        var lines = plan.lines().stream()
                .map(l -> new ImportReport.Line(
                        l.number, l.sku, l.status, List.<Issue>copyOf(l.errors), List.<Issue>copyOf(l.warnings)))
                .toList();
        int failed =
                (int) lines.stream().filter(l -> l.status() == Status.ERROR).count();
        int skipped =
                (int) lines.stream().filter(l -> l.status() == Status.SKIPPED).count();
        // Un groupe annulé n'a rien créé : les compteurs ne comptent que ce qui a abouti.
        return new ImportReport(
                dryRun, lines.size(), created, updated, unchanged, failed, skipped, categoriesCreated, lines);
    }
}
