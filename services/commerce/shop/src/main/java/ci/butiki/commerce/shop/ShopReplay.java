package ci.butiki.commerce.shop;

import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Rejoue la fermeture d'une boutique après la restauration d'une sauvegarde. */
@Service
public class ShopReplay {

    public enum Result {
        DONE,
        /** L'effacement attend une commande en cours ou le stockage ; la tâche de fermeture le reprendra. */
        PENDING,
        /** La boutique n'existe pas dans la sauvegarde restaurée. */
        ABSENT
    }

    private final ShopClosures closures;

    ShopReplay(ShopClosures closures) {
        this.closures = closures;
    }

    public Result replay(UUID shopId, Instant closedAt, boolean purged) {
        return closures.replay(shopId, closedAt, purged);
    }
}
