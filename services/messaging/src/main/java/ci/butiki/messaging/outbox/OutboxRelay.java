package ci.butiki.messaging.outbox;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Relais outbox : lit les événements non publiés de chaque table, les envoie à RabbitMQ, puis les marque publiés.
 *
 * <p>Livraison « au moins une fois » : si l'application s'arrête entre l'envoi et le marquage, le lot repart au
 * prochain passage ; le consommateur ignore un {@code id} déjà traité. Si RabbitMQ est indisponible, rien n'est
 * marqué, et le relais réessaie après une attente qui double à chaque échec (plafonnée) : les changements métier,
 * eux, continuent d'être enregistrés.
 */
class OutboxRelay {

    private static final Logger LOG = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxStore store;
    private final EventPublisher publisher;
    private final TransactionOperations transactions;
    private final OutboxProperties properties;
    private final Clock clock;

    private int failures;
    private Instant retryAt = Instant.MIN;

    OutboxRelay(
            OutboxStore store,
            EventPublisher publisher,
            TransactionOperations transactions,
            OutboxProperties properties,
            Clock clock) {
        this.store = store;
        this.publisher = publisher;
        this.transactions = transactions;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${butiki.outbox.poll-interval:1s}")
    void run() {
        if (clock.instant().isBefore(retryAt)) {
            return;
        }
        try {
            for (String table : properties.tables()) {
                drain(table);
            }
            failures = 0;
        } catch (RuntimeException e) {
            failures++;
            Duration wait = backoff();
            retryAt = clock.instant().plus(wait);
            LOG.warn("Publication des événements impossible, nouvel essai dans {} : {}", wait, e.toString());
        }
    }

    /** Publie la table lot par lot, jusqu'à ce qu'il ne reste rien. */
    private void drain(String table) {
        int published;
        do {
            Integer count = transactions.execute(status -> {
                List<PendingEvent> batch = store.lockBatch(table, properties.batchSize());
                if (!batch.isEmpty()) {
                    publisher.publish(batch);
                    store.markPublished(
                            table, batch.stream().map(PendingEvent::id).toList());
                }
                return batch.size();
            });
            published = count == null ? 0 : count;
        } while (published == properties.batchSize());
    }

    private Duration backoff() {
        Duration wait = properties.pollInterval().multipliedBy(1L << Math.min(failures - 1, 16));
        return wait.compareTo(properties.maxBackoff()) > 0 ? properties.maxBackoff() : wait;
    }
}
