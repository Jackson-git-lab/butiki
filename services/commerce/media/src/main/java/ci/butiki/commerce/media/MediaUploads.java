package ci.butiki.commerce.media;

import ci.butiki.commerce.media.MediaRejectedException.Reason;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Envoi d'une image en deux temps : l'API donne une URL signée, le navigateur y envoie le fichier directement
 * (il ne passe pas par nos serveurs), puis confirme. L'URL n'accepte que le type et la taille annoncés.
 */
@Service
class MediaUploads {

    static final Set<String> TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    record Upload(Media media, URI url, Instant expiresAt) {}

    private final MediaRepository media;
    private final MediaStorage storage;
    private final MediaProcessor processor;
    private final MediaProperties properties;
    private final Clock clock;
    private final ShopDirectory shops;

    MediaUploads(
            MediaRepository media,
            MediaStorage storage,
            MediaProcessor processor,
            MediaProperties properties,
            Clock clock,
            ShopDirectory shops) {
        this.shops = shops;
        this.media = media;
        this.storage = storage;
        this.processor = processor;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    Upload start(String contentType, long sizeBytes) {
        if (contentType == null || !TYPES.contains(contentType)) {
            throw new MediaRejectedException(Reason.UNSUPPORTED_TYPE);
        }
        if (sizeBytes <= 0 || sizeBytes > properties.maxBytes()) {
            throw new MediaRejectedException(Reason.TOO_LARGE);
        }
        if (shops.isClosed(ShopContext.require())) {
            throw new MediaRejectedException(Reason.SHOP_CLOSED);
        }
        Media item = media.save(new Media(ShopContext.require(), contentType, sizeBytes));
        URI url = storage.presignUpload(item.originalKey(), contentType, sizeBytes, properties.uploadUrlTtl());
        return new Upload(item, url, clock.instant().plus(properties.uploadUrlTtl()));
    }

    /** Vérifie que le fichier est bien arrivé, puis lance le traitement. Rejouable sans effet. */
    @Transactional
    Media complete(UUID mediaId) {
        Media item = find(mediaId);
        if (item.getStatus() != MediaStatus.PENDING_UPLOAD) {
            return item;
        }
        long received = storage.size(item.originalKey()).orElse(-1L);
        if (received != item.getSizeBytes()) {
            throw new MediaRejectedException(Reason.NOT_UPLOADED);
        }
        item.processing();
        Media saved = media.save(item);
        UUID shopId = saved.getShopId();
        afterCommit(() -> processor.submit(shopId, mediaId));
        return saved;
    }

    @Transactional(readOnly = true)
    Media get(UUID mediaId) {
        return find(mediaId);
    }

    /** Adresse publique d'une largeur. */
    URI url(Media item, int width) {
        return URI.create(properties.publicBaseUrl().toString().replaceAll("/+$", "") + "/" + item.sizeKey(width));
    }

    private Media find(UUID mediaId) {
        return media.findById(new Media.Key(ShopContext.require(), mediaId))
                .orElseThrow(() -> new MediaRejectedException(Reason.NOT_FOUND));
    }

    /** Le traitement ne doit voir le média qu'une fois l'état PROCESSING enregistré. */
    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
