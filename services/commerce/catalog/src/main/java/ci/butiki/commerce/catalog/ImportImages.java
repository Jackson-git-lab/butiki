package ci.butiki.commerce.catalog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * Images d'un import : téléchargement (adresses vérifiées, voir {@link ImageFetcher}) puis stockage par le module des
 * médias. Appelé hors de toute transaction ; les téléchargements d'un produit se font en parallèle, dans la limite de
 * {@code butiki.import.images.concurrency} pour toute l'application, le stockage reste sur le fil de l'appelant (qui
 * porte le contexte de la boutique).
 */
@Service
class ImportImages {

    static final String LIMIT = "image-limit";

    /** Une image qui n'a pas pu être importée, à signaler sur sa ligne avec un code générique. */
    record Problem(int line, String code) {}

    record Result(Map<String, List<ProductImage>> bySku, List<Problem> problems) {}

    private final ImportImageProperties properties;
    private final ImageFetcher fetcher;
    private final ImageIntake intake;
    private final ExecutorService pool;

    @org.springframework.beans.factory.annotation.Autowired
    ImportImages(ImportImageProperties properties, ObjectProvider<ImageIntake> intake) {
        this(properties, new ImageFetcher(properties), intake.getIfAvailable());
    }

    ImportImages(ImportImageProperties properties, ImageFetcher fetcher, ImageIntake intake) {
        this.properties = properties;
        this.fetcher = fetcher;
        this.intake = intake;
        this.pool = Executors.newFixedThreadPool(
                Math.max(1, properties.concurrency()),
                Thread.ofPlatform().name("import-images-", 0).daemon().factory());
    }

    /** Sans cela, la colonne image reste ignorée (avertissement). */
    boolean available() {
        return properties.enabled() && intake != null;
    }

    /** Forme de l'adresse seulement, sans réseau (simulation) : le code du refus, ou {@code null}. */
    String check(String url) {
        try {
            ImageUrls.parse(url, properties);
            return null;
        } catch (ImageFailure e) {
            return e.code();
        }
    }

    /** Message rendu à l'utilisateur pour un code ; jamais de détail venu du réseau. */
    static String message(String code) {
        return switch (code) {
            case ImageFailure.BLOCKED ->
                "Adresse d'image refusée : seules les adresses publiques en https sont acceptées";
            case ImageFailure.TOO_LARGE -> "Image trop lourde";
            case ImageFailure.UNREACHABLE -> "Image injoignable";
            case LIMIT -> "Trop d'images : celles au-delà de la limite ne sont pas importées";
            default -> "Image invalide : JPEG, PNG ou WebP attendu";
        };
    }

    /** Importe les images de ces produits (dans l'ordre) ; un échec n'empêche ni les autres images ni le produit. */
    Result importFor(UUID shopId, List<ImportPlan.Product> products) {
        var bySku = new HashMap<String, List<ProductImage>>();
        var problems = new ArrayList<Problem>();
        int budget = properties.maxPerImport();
        for (ImportPlan.Product product : products) {
            var refs = new ArrayList<ImportPlan.ImageRef>();
            for (ImportPlan.ImageRef ref : product.images()) {
                if (refs.size() >= Math.min(properties.maxPerProduct(), ProductImage.MAX) || budget <= 0) {
                    problems.add(new Problem(ref.line(), LIMIT));
                } else {
                    refs.add(ref);
                    budget--;
                }
            }
            var stored = fetchAll(shopId, refs, problems);
            if (!stored.isEmpty()) {
                bySku.put(product.sku().toLowerCase(java.util.Locale.ROOT), stored);
            }
        }
        return new Result(bySku, problems);
    }

    private List<ProductImage> fetchAll(UUID shopId, List<ImportPlan.ImageRef> refs, List<Problem> problems) {
        var futures = new ArrayList<Future<byte[]>>();
        for (var ref : refs) {
            futures.add(pool.submit(() -> fetcher.fetch(ref.url())));
        }
        var stored = new ArrayList<ProductImage>();
        for (int i = 0; i < refs.size(); i++) {
            int line = refs.get(i).line();
            try {
                byte[] content = futures.get(i).get();
                stored.add(intake.store(shopId, content));
            } catch (ExecutionException e) {
                problems.add(new Problem(
                        line, e.getCause() instanceof ImageFailure f ? f.code() : ImageFailure.UNREACHABLE));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                problems.add(new Problem(line, ImageFailure.UNREACHABLE));
            } catch (ImageIntake.Rejected e) {
                problems.add(new Problem(line, e.tooLarge() ? ImageFailure.TOO_LARGE : ImageFailure.INVALID));
            } catch (RuntimeException e) {
                problems.add(new Problem(line, ImageFailure.INVALID));
            }
        }
        return stored;
    }
}
