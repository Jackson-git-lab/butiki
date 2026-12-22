package ci.butiki.commerce.media;

import ci.butiki.commerce.media.MediaRejectedException.Reason;
import ci.butiki.commerce.tenancy.ShopContext;
import java.util.Comparator;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** Stocke et traite une image déjà en mémoire ; le type se lit dans les octets, jamais dans un nom ou un en-tête. */
@Service
class MediaImports implements MediaIntake {

    private final MediaRepository media;
    private final MediaStorage storage;
    private final MediaProcessor processor;
    private final MediaUploads uploads;
    private final MediaProperties properties;

    MediaImports(
            MediaRepository media,
            MediaStorage storage,
            MediaProcessor processor,
            MediaUploads uploads,
            MediaProperties properties) {
        this.media = media;
        this.storage = storage;
        this.processor = processor;
        this.uploads = uploads;
        this.properties = properties;
    }

    @Override
    public Stored store(UUID shopId, byte[] content) {
        String type = sniff(content);
        if (type == null) {
            throw new MediaRejectedException(Reason.UNSUPPORTED_TYPE);
        }
        if (content.length > properties.maxBytes()) {
            throw new MediaRejectedException(Reason.TOO_LARGE);
        }
        return ShopContext.run(shopId, () -> {
            Media item = new Media(shopId, type, content.length);
            storage.write(item.originalKey(), content, type, null);
            item.processing();
            media.save(item);
            processor.process(shopId, item.getId());
            Media done = media.findById(new Media.Key(shopId, item.getId())).orElseThrow();
            if (done.getStatus() != MediaStatus.READY) {
                storage.delete(item.originalKey());
                throw new MediaRejectedException(Reason.UNSUPPORTED_TYPE);
            }
            var widths = done.getWidths().stream().sorted().toList();
            String srcset = widths.stream()
                    .map(w -> uploads.url(done, w) + " " + w + "w")
                    .collect(Collectors.joining(", "));
            int largest = widths.stream().max(Comparator.naturalOrder()).orElseThrow();
            return new Stored(done.getId(), uploads.url(done, largest).toString(), srcset);
        });
    }

    /** JPEG, PNG ou WebP d'après la signature ; {@code null} sinon. */
    static String sniff(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (b.length >= 8
                && (b[0] & 0xFF) == 0x89
                && b[1] == 'P'
                && b[2] == 'N'
                && b[3] == 'G'
                && b[4] == 0x0D
                && b[5] == 0x0A
                && b[6] == 0x1A
                && b[7] == 0x0A) {
            return "image/png";
        }
        if (b.length >= 12
                && b[0] == 'R'
                && b[1] == 'I'
                && b[2] == 'F'
                && b[3] == 'F'
                && b[8] == 'W'
                && b[9] == 'E'
                && b[10] == 'B'
                && b[11] == 'P') {
            return "image/webp";
        }
        return null;
    }
}
