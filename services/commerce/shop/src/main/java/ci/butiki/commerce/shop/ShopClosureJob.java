package ci.butiki.commerce.shop;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Reprend les fermetures de boutique en cours. Plusieurs instances se départagent par le verrou de la boutique. */
@Component
class ShopClosureJob {

    private static final Logger LOG = LoggerFactory.getLogger(ShopClosureJob.class);

    private final ShopClosures closures;

    ShopClosureJob(ShopClosures closures) {
        this.closures = closures;
    }

    @Scheduled(
            fixedDelayString = "${butiki.privacy.closure-interval:1h}",
            initialDelayString = "${butiki.privacy.closure-interval:1h}")
    void run() {
        for (UUID shopId : closures.pending()) {
            try {
                closures.advance(shopId);
            } catch (RuntimeException e) {
                // Une boutique en échec ne bloque pas les autres ; elle sera reprise au prochain passage.
                LOG.warn("Fermeture de la boutique {} non avancée : {}", shopId, e.toString());
            }
        }
    }
}
