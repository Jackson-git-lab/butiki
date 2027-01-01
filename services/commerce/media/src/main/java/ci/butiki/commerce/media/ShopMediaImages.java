package ci.butiki.commerce.media;

import ci.butiki.commerce.tenancy.MediaImages;
import ci.butiki.commerce.tenancy.ShopContext;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Donne aux autres modules les adresses d'une image prête de la boutique courante. */
@Component
class ShopMediaImages implements MediaImages {

    private final MediaRepository media;
    private final MediaUploads uploads;

    ShopMediaImages(MediaRepository media, MediaUploads uploads) {
        this.media = media;
        this.uploads = uploads;
    }

    @Override
    public Optional<Image> ready(UUID mediaId) {
        return media.findById(new Media.Key(ShopContext.require(), mediaId))
                .filter(item -> item.getStatus() == MediaStatus.READY
                        && !item.getWidths().isEmpty())
                .map(item -> {
                    int largest = item.getWidths().stream()
                            .mapToInt(Integer::intValue)
                            .max()
                            .orElseThrow();
                    String srcset = item.getWidths().stream()
                            .map(width -> uploads.url(item, width) + " " + width + "w")
                            .collect(Collectors.joining(", "));
                    return new Image(uploads.url(item, largest).toString(), srcset);
                });
    }
}
