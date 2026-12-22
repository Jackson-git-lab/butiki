package ci.butiki.commerce.catalog;

import ci.butiki.commerce.catalog.ImportReport.Issue;
import ci.butiki.commerce.catalog.ImportReport.Status;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Ce que dit le fichier, vérifié ligne par ligne et regroupé par produit, sans toucher à la base. Les lignes d'un
 * même SKU forment un produit : une ligne de produit seul, ou une ligne par variante (colonnes option et valeur),
 * éventuellement précédées d'une ligne de produit qui porte le nom et le prix.
 */
final class ImportPlan {

    /** Une variante : options et stock ; {@code price} seulement si elle diffère de celui du produit. */
    record Variant(Map<String, String> options, Long price, int stock) {}

    /**
     * @param description {@code null} : cellule vide, la description existante reste
     * @param categoryName {@code null} : cellule vide, la catégorie existante reste
     * @param stock {@code null} : cellule vide ; produit sans variantes seulement
     * @param ownedLines numéros des lignes du fichier qui forment ce produit
     * @param images adresses d'images demandées, sans doublon, avec la ligne qui les porte
     */
    record Product(
            String sku,
            String name,
            String description,
            long price,
            String categoryName,
            Integer stock,
            List<Variant> variants,
            List<Integer> ownedLines,
            List<ImageRef> images) {

        Product(
                String sku,
                String name,
                String description,
                long price,
                String categoryName,
                Integer stock,
                List<Variant> variants,
                List<Integer> ownedLines) {
            this(sku, name, description, price, categoryName, stock, variants, ownedLines, List.of());
        }
    }

    /** Adresse d'une image et ligne du fichier où elle figure. */
    record ImageRef(int line, String url) {}

    /** Au plus ce nombre d'adresses lues par cellule : le reste est ignoré (le plafond par produit est plus bas). */
    static final int MAX_IMAGES_PER_CELL = 20;

    /** État d'une ligne du fichier, complété par l'import. */
    static final class Line {
        final int number;
        String sku = "";
        Status status;
        final List<Issue> errors = new ArrayList<>();
        final List<Issue> warnings = new ArrayList<>();

        Line(int number) {
            this.number = number;
        }

        void error(ImportColumn column, String code, String message) {
            errors.add(new Issue(column == null ? null : column.key, code, message));
        }

        void warn(ImportColumn column, String code, String message) {
            warnings.add(new Issue(column == null ? null : column.key, code, message));
        }
    }

    private final List<Line> lines;
    private final List<Product> products;

    private ImportPlan(List<Line> lines, List<Product> products) {
        this.lines = lines;
        this.products = products;
    }

    List<Line> lines() {
        return lines;
    }

    /** Produits dont toutes les lignes sont valides. */
    List<Product> products() {
        return products;
    }

    Line line(int number) {
        return lines.stream().filter(l -> l.number == number).findFirst().orElseThrow();
    }

    static ImportPlan build(CsvTable table, int fractionDigits) {
        Map<ImportColumn, Integer> index = columns(table);
        var lines = new ArrayList<Line>();
        var groups = new LinkedHashMap<String, Group>();
        for (CsvTable.Row row : table.rows()) {
            Line line = new Line(row.line());
            lines.add(line);
            Cells cells = new Cells(row, index);
            if (row.cells().size() > table.header().size()
                    && row.cells().subList(table.header().size(), row.cells().size()).stream()
                            .anyMatch(c -> !c.isBlank())) {
                line.error(null, "extra-cells", "Cette ligne a plus de cellules que l'en-tête");
            }
            String sku = cells.text(ImportColumn.SKU);
            line.sku = sku;
            if (sku.isEmpty()) {
                line.error(ImportColumn.SKU, "required", "La référence est obligatoire");
            } else {
                checkText(line, ImportColumn.SKU, sku, 64);
            }
            if (!line.errors.isEmpty()) {
                taint(groups, sku);
                line.status = Status.ERROR;
                continue;
            }
            Group group = groups.computeIfAbsent(sku.toLowerCase(Locale.ROOT), k -> new Group(sku));
            group.add(line, cells, fractionDigits);
        }
        var products = new ArrayList<Product>();
        for (Group group : groups.values()) {
            group.finish(products);
        }
        return new ImportPlan(lines, products);
    }

    private static void taint(Map<String, Group> groups, String sku) {
        if (!sku.isEmpty()) {
            groups.computeIfAbsent(sku.toLowerCase(Locale.ROOT), k -> new Group(sku)).tainted = true;
        }
    }

    private static Map<ImportColumn, Integer> columns(CsvTable table) {
        var index = new EnumMap<ImportColumn, Integer>(ImportColumn.class);
        for (int i = 0; i < table.header().size(); i++) {
            var column = ImportColumn.of(table.header().get(i));
            if (column.isPresent() && index.putIfAbsent(column.get(), i) != null) {
                throw ImportRejectedException.file(
                        "import.duplicate-column",
                        "La colonne « " + column.get().templateHeader + " » apparaît deux fois",
                        Map.of("columns", List.of(column.get().key)));
            }
        }
        List<String> missing = new ArrayList<>();
        for (ImportColumn column : ImportColumn.values()) {
            if (column.required && !index.containsKey(column)) {
                missing.add(column.key);
            }
        }
        if (!missing.isEmpty()) {
            throw ImportRejectedException.file(
                    "import.missing-columns",
                    "Colonnes obligatoires absentes : " + String.join(", ", missing),
                    Map.of("columns", missing));
        }
        return index;
    }

    /** Texte d'une cellule, rogné ; vide si la colonne ou la cellule manque. */
    private record Cells(CsvTable.Row row, Map<ImportColumn, Integer> index) {

        String text(ImportColumn column) {
            Integer at = index.get(column);
            return at == null || at >= row.cells().size()
                    ? ""
                    : row.cells().get(at).strip();
        }
    }

    private static final String FORMULA_START = "=+-@\t\r";

    /** Vérifie un texte libre : longueur et début qu'un tableur lirait comme une formule. */
    private static void checkText(Line line, ImportColumn column, String value, int max) {
        if (value.isEmpty()) {
            return;
        }
        if (FORMULA_START.indexOf(value.charAt(0)) >= 0) {
            line.error(
                    column,
                    "formula",
                    "Une cellule ne peut pas commencer par = + - ou @ : un tableur la lirait comme une formule");
        } else if (value.length() > max) {
            line.error(column, "too-long", "Au plus " + max + " caractères");
        } else if (value.chars().anyMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\t')) {
            line.error(column, "invalid-characters", "Caractères de contrôle interdits");
        }
    }

    /** Les lignes d'un même SKU. */
    private static final class Group {

        final String sku;
        boolean tainted;
        final List<Line> lines = new ArrayList<>();
        String name;
        String description;
        String category;
        Long price;
        Integer simpleStock;
        Line productRowLine;
        boolean variantRows;
        final List<Variant> variants = new ArrayList<>();
        final List<ImageRef> images = new ArrayList<>();
        final Set<Map<String, String>> seenOptions = new java.util.HashSet<>();

        Group(String sku) {
            this.sku = sku;
        }

        void add(Line line, Cells cells, int fractionDigits) {
            boolean first = lines.isEmpty();
            lines.add(line);

            String name = cells.text(ImportColumn.NAME);
            String description = cells.text(ImportColumn.DESCRIPTION);
            String category = cells.text(ImportColumn.CATEGORY);
            String priceText = cells.text(ImportColumn.PRICE);
            String stockText = cells.text(ImportColumn.STOCK);
            String optionText = cells.text(ImportColumn.OPTION);
            String valueText = cells.text(ImportColumn.VALUE);

            if (first) {
                if (name.isEmpty()) {
                    line.error(ImportColumn.NAME, "required", "Le nom est obligatoire");
                } else if (name.strip().length() < 2) {
                    line.error(ImportColumn.NAME, "too-short", "Au moins 2 caractères");
                }
            } else if (!name.isEmpty() && !same(name, this.name)) {
                line.error(ImportColumn.NAME, "conflict", "Le nom diffère de celui de la première ligne de ce SKU");
            }
            checkText(line, ImportColumn.NAME, name, 120);
            checkText(line, ImportColumn.DESCRIPTION, description, 5000);
            if (!first && !description.isEmpty() && this.description != null && !same(description, this.description)) {
                line.error(
                        ImportColumn.DESCRIPTION,
                        "conflict",
                        "La description diffère de celle de la première ligne de ce SKU");
            }
            checkText(line, ImportColumn.CATEGORY, category, 60);
            if (!first && !category.isEmpty() && this.category != null && !same(category, this.category)) {
                line.error(
                        ImportColumn.CATEGORY,
                        "conflict",
                        "La catégorie diffère de celle de la première ligne de ce SKU");
            }

            Long linePrice = null;
            if (priceText.isEmpty()) {
                if (first) {
                    line.error(ImportColumn.PRICE, "required", "Le prix est obligatoire");
                }
            } else {
                try {
                    linePrice = ImportPrices.parse(priceText, fractionDigits);
                } catch (ImportPrices.PriceException e) {
                    line.error(ImportColumn.PRICE, e.problem().code, e.problem().message);
                }
            }

            Integer stock = null;
            if (!stockText.isEmpty()) {
                stock = parseStock(line, stockText);
            }

            Map<String, String> options = parseOptions(line, optionText, valueText);

            for (String url : imageUrls(cells.text(ImportColumn.IMAGE))) {
                if (images.stream().noneMatch(i -> i.url().equals(url))) {
                    images.add(new ImageRef(line.number, url));
                }
            }

            if (options != null && options.isEmpty()) {
                if (!first) {
                    line.error(
                            null,
                            variantRows ? "mixed-variants" : "duplicate-sku",
                            variantRows
                                    ? "Ligne sans option au milieu des variantes de ce SKU"
                                    : "Ce SKU apparaît déjà dans le fichier");
                }
            } else if (options != null) {
                variantRows = true;
            }

            if (first) {
                this.name = name;
                this.description = description.isEmpty() ? null : description;
                this.category = category.isEmpty() ? null : category;
                this.price = linePrice;
            }

            if (line.errors.isEmpty() && options != null) {
                if (options.isEmpty()) {
                    simpleStock = stock;
                    productRowLine = line;
                } else {
                    if (!seenOptions.add(lower(options))) {
                        line.error(null, "duplicate-variant", "Cette variante apparaît déjà pour ce SKU");
                    } else if (variants.size() >= ProductRequest.MAX_VARIANTS) {
                        line.error(
                                null,
                                "too-many-variants",
                                "Au plus " + ProductRequest.MAX_VARIANTS + " variantes par produit");
                    } else {
                        Long variantPrice = linePrice == null || linePrice.equals(price) ? null : linePrice;
                        variants.add(new Variant(options, variantPrice, stock == null ? 0 : stock));
                    }
                }
            }
            if (!line.errors.isEmpty()) {
                line.status = Status.ERROR;
                tainted = true;
            }
        }

        void finish(List<Product> products) {
            for (Line line : lines) {
                if (line.status == Status.ERROR) {
                    continue;
                }
                if (tainted) {
                    line.status = Status.SKIPPED;
                    line.warn(
                            null,
                            "product-skipped",
                            "Ce produit n'est pas importé : une autre ligne de ce SKU est en erreur");
                }
            }
            if (tainted || lines.isEmpty()) {
                return;
            }
            if (!variants.isEmpty() && simpleStock != null) {
                productRowLine.warn(
                        ImportColumn.STOCK,
                        "stock-ignored",
                        "Le stock d'un produit à variantes est la somme de ses variantes");
            }
            products.add(new Product(
                    sku,
                    name.strip(),
                    description,
                    price,
                    category,
                    variants.isEmpty() ? simpleStock : null,
                    List.copyOf(variants),
                    lines.stream().map(l -> l.number).toList(),
                    List.copyOf(images)));
        }

        /** Adresses d'une cellule, séparées par « | » ou des espaces (une adresse n'en contient pas). */
        private static List<String> imageUrls(String cell) {
            if (cell.isEmpty()) {
                return List.of();
            }
            return java.util.Arrays.stream(cell.split("[|\\s]+"))
                    .filter(u -> !u.isEmpty())
                    .limit(MAX_IMAGES_PER_CELL)
                    .toList();
        }

        private static Map<String, String> lower(Map<String, String> options) {
            var out = new java.util.TreeMap<String, String>();
            options.forEach((k, v) -> out.put(k.toLowerCase(Locale.ROOT), v.toLowerCase(Locale.ROOT)));
            return out;
        }

        private static boolean same(String a, String b) {
            return a.strip().equalsIgnoreCase(b == null ? "" : b.strip());
        }

        private static Integer parseStock(Line line, String text) {
            String digits = text.replaceAll("[\\s\\u00A0\\u202F]", "");
            if (!digits.matches("-?\\d{1,12}([.,]0+)?")) {
                line.error(ImportColumn.STOCK, "invalid-number", "Stock illisible : un nombre entier est attendu");
                return null;
            }
            long value = Long.parseLong(digits.replaceAll("[.,]0+$", ""));
            if (value < 0) {
                line.error(ImportColumn.STOCK, "negative", "Le stock ne peut pas être négatif");
                return null;
            }
            if (value > 100_000_000L) {
                line.error(ImportColumn.STOCK, "too-large", "Stock trop élevé");
                return null;
            }
            return (int) value;
        }

        /** Options d'une ligne : « Taille|Couleur » et « M|Rouge » ; vide sans variante ; {@code null} si erreur. */
        private static Map<String, String> parseOptions(Line line, String optionText, String valueText) {
            if (optionText.isEmpty() && valueText.isEmpty()) {
                return Map.of();
            }
            checkText(line, ImportColumn.OPTION, optionText, 200);
            checkText(line, ImportColumn.VALUE, valueText, 300);
            if (optionText.isEmpty() || valueText.isEmpty()) {
                line.error(
                        optionText.isEmpty() ? ImportColumn.OPTION : ImportColumn.VALUE,
                        "option-mismatch",
                        "L'option et sa valeur vont ensemble : renseignez les deux colonnes");
                return null;
            }
            String[] names = optionText.split("\\|", -1);
            String[] values = valueText.split("\\|", -1);
            if (names.length != values.length) {
                line.error(
                        ImportColumn.VALUE, "option-mismatch", "Autant de valeurs que d'options, séparées par « | »");
                return null;
            }
            if (names.length > 5) {
                line.error(ImportColumn.OPTION, "too-many-options", "Au plus 5 options par variante");
                return null;
            }
            var options = new LinkedHashMap<String, String>();
            for (int i = 0; i < names.length; i++) {
                String key = names[i].strip();
                String value = values[i].strip();
                if (key.isEmpty() || value.isEmpty() || key.length() > 40 || value.length() > 60) {
                    line.error(
                            ImportColumn.OPTION,
                            "option-mismatch",
                            "Option et valeur non vides, de 40 et 60 caractères au plus");
                    return null;
                }
                if (options.keySet().stream().anyMatch(k -> k.equalsIgnoreCase(key))) {
                    line.error(ImportColumn.OPTION, "option-mismatch", "Une option ne peut pas être répétée");
                    return null;
                }
                options.put(key, value);
            }
            return options;
        }
    }
}
