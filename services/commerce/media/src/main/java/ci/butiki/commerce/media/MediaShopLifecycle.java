package ci.butiki.commerce.media;

import ci.butiki.commerce.tenancy.ShopLifecycle;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Efface les photos et le logo d'une boutique fermée : les fichiers d'abord, puis les lignes. Le stockage est lu par le
 * préfixe de la boutique, pour prendre aussi les fichiers qu'aucune ligne ne décrit (traitement en échec en cours de
 * route). Une panne du stockage laisse les lignes, et la reprise recommence.
 */
@Component
class MediaShopLifecycle implements ShopLifecycle {

    private final MediaRepository media;
    private final MediaStorage storage;
    private final TransactionTemplate transaction;

    MediaShopLifecycle(MediaRepository media, MediaStorage storage, PlatformTransactionManager transactionManager) {
        this.media = media;
        this.storage = storage;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Override
    public boolean purge(UUID shopId) {
        storage.keys("shops/" + shopId + "/media/").forEach(storage::delete);
        transaction.executeWithoutResult(status -> media.deleteAll(media.findAll()));
        return true;
    }
}
