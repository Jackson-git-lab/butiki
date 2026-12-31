package ci.butiki.commerce.media;

import ci.butiki.commerce.tenancy.ShopContext;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Traitement en arrière-plan : lit l'original, écrit une version WebP par largeur, marque le média prêt, puis efface
 * l'original. Le calcul se fait hors transaction (il peut durer plusieurs secondes) ; seules les mises à jour de
 * l'état en ouvrent une, dans la boutique du média.
 */
class MediaProcessor {

    /** Les fichiers d'une version ne changent jamais : le navigateur et le CDN peuvent les garder un an. */
    static final String IMMUTABLE = "public, max-age=31536000, immutable";

    private static final Logger log = LoggerFactory.getLogger(MediaProcessor.class);

    private final MediaRepository media;
    private final MediaStorage storage;
    private final ImageResizer resizer;
    private final MediaProperties properties;
    private final TransactionTemplate tx;
    private final Executor executor;

    MediaProcessor(
            MediaRepository media,
            MediaStorage storage,
            ImageResizer resizer,
            MediaProperties properties,
            TransactionTemplate tx,
            Executor executor) {
        this.media = media;
        this.storage = storage;
        this.resizer = resizer;
        this.properties = properties;
        this.tx = tx;
        this.executor = executor;
    }

    void submit(UUID shopId, UUID mediaId) {
        executor.execute(() -> process(shopId, mediaId));
    }

    void process(UUID shopId, UUID mediaId) {
        ShopContext.run(shopId, () -> {
            Media item = tx.execute(
                    s -> media.findById(new Media.Key(shopId, mediaId)).orElse(null));
            if (item == null || item.getStatus() != MediaStatus.PROCESSING) {
                return null;
            }
            try {
                var result = resizer.resize(storage.read(item.originalKey()), properties.widths());
                var widths = new ArrayList<Integer>();
                for (var size : result.sizes()) {
                    storage.write(item.sizeKey(size.width()), size.webp(), "image/webp", IMMUTABLE);
                    widths.add(size.width());
                }
                update(item, m -> m.ready(result.width(), result.height(), widths));
                deleteOriginal(item);
            } catch (ImageResizer.UnreadableImageException e) {
                log.info("Image {} refusée : {}", mediaId, e.getMessage());
                update(item, m -> m.failed("unreadable"));
                storage.delete(item.originalKey());
            } catch (RuntimeException e) {
                log.warn("Traitement de l'image {} en échec", mediaId, e);
                update(item, m -> m.failed("processing-error"));
            }
            return null;
        });
    }

    /** L'original garde les métadonnées de l'appareil (position GPS) : il ne reste pas une fois les tailles écrites. */
    private void deleteOriginal(Media item) {
        try {
            storage.delete(item.originalKey());
        } catch (RuntimeException e) {
            // Le média reste prêt ; la purge périodique reprendra l'effacement.
            log.warn("Original de l'image {} non effacé", item.getId(), e);
        }
    }

    private void update(Media item, java.util.function.Consumer<Media> change) {
        tx.executeWithoutResult(s -> media.findById(new Media.Key(item.getShopId(), item.getId()))
                .ifPresent(m -> {
                    change.accept(m);
                    media.save(m);
                }));
    }
}
