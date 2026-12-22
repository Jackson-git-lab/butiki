package ci.butiki.commerce;

import ci.butiki.commerce.catalog.ImageIntake;
import ci.butiki.commerce.catalog.ProductImage;
import ci.butiki.commerce.media.MediaIntake;
import ci.butiki.commerce.media.MediaRejectedException;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Relie l'import de produits au module des médias : le catalogue ne connaît que {@link ImageIntake}. */
@Component
class MediaImageIntake implements ImageIntake {

    private final MediaIntake media;

    MediaImageIntake(MediaIntake media) {
        this.media = media;
    }

    @Override
    public ProductImage store(UUID shopId, byte[] content) {
        try {
            var stored = media.store(shopId, content);
            return new ProductImage(stored.mediaId(), stored.url(), stored.srcset());
        } catch (MediaRejectedException e) {
            throw new Rejected(e.reason() == MediaRejectedException.Reason.TOO_LARGE);
        }
    }
}
