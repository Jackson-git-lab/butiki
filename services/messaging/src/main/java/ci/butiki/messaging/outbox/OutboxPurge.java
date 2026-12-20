package ci.butiki.messaging.outbox;

import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Supprime des tables outbox les événements publiés depuis plus que la durée de rétention
 * ({@code butiki.outbox.retention}, 7 jours par défaut). Un événement non publié n'est jamais supprimé, quel que soit
 * son âge : le relais le publiera. La suppression se fait par paquets, chacun dans sa propre transaction, pour ne pas
 * garder de verrous longtemps.
 */
class OutboxPurge {

    private static final Logger LOG = LoggerFactory.getLogger(OutboxPurge.class);

    private final OutboxStore store;
    private final OutboxProperties properties;
    private final Clock clock;

    OutboxPurge(OutboxStore store, OutboxProperties properties, Clock clock) {
        this.store = store;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(
            fixedDelayString = "${butiki.outbox.purge-interval:1h}",
            initialDelayString = "${butiki.outbox.purge-interval:1h}")
    void run() {
        Instant cutoff = clock.instant().minus(properties.retention());
        for (String table : properties.tables()) {
            try {
                purge(table, cutoff);
            } catch (RuntimeException e) {
                // Une table en échec ne bloque ni les autres ni le relais ; la purge repasse à la prochaine échéance.
                LOG.warn("Purge de {} impossible : {}", table, e.toString());
            }
        }
    }

    private void purge(String table, Instant cutoff) {
        long total = 0;
        int deleted;
        do {
            deleted = store.purgePublished(table, cutoff, properties.purgeBatchSize());
            total += deleted;
        } while (deleted == properties.purgeBatchSize());
        if (total > 0) {
            LOG.info("{} événements publiés avant {} supprimés de {}", total, cutoff, table);
        }
    }
}
