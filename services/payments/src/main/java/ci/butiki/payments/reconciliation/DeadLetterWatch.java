package ci.butiki.payments.reconciliation;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Surveille les files mortes de Paiements. Un message qui y arrive est de l'argent qui ne bouge pas, un reversement ou
 * un remboursement jamais créé : la jauge {@code butiki_payments_dlq} doit rester à 0, et chaque lecture non nulle
 * laisse une ligne d'erreur dans le journal.
 */
@Component
class DeadLetterWatch implements MeterBinder {

    private static final Logger LOG = LoggerFactory.getLogger(DeadLetterWatch.class);

    static final List<String> QUEUES = List.of(
            "payments.order-awaiting-payment.dlq",
            "payments.order-cancelled.dlq",
            "payments.order-paid.dlq",
            "payments.order-refunded.dlq",
            "payments.order-payment-declined.dlq",
            "payments.shop-closed.dlq");

    private final AmqpAdmin admin;
    private final Map<String, Double> depths = new ConcurrentHashMap<>();

    DeadLetterWatch(AmqpAdmin admin) {
        this.admin = admin;
    }

    @Scheduled(
            fixedDelayString = "${butiki.payments.reconciliation.dead-letter-check:5m}",
            initialDelayString = "${butiki.payments.reconciliation.dead-letter-initial-delay:1m}")
    void check() {
        for (String queue : QUEUES) {
            try {
                QueueInformation info = admin.getQueueInfo(queue);
                double depth = info == null ? 0 : info.getMessageCount();
                depths.put(queue, depth);
                if (depth > 0) {
                    LOG.error("File morte {} non vide : {} message(s) à rejouer ou à traiter à la main", queue, (long)
                            depth);
                }
            } catch (RuntimeException e) {
                // RabbitMQ ne répond pas : la dernière valeur reste, la prochaine lecture réessaiera.
                LOG.warn("File morte {} illisible : {}", queue, e.toString());
            }
        }
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        for (String queue : QUEUES) {
            Gauge.builder("butiki.payments.dlq", depths, map -> map.getOrDefault(queue, 0.0))
                    .tag("queue", queue)
                    .description("Messages dans la file morte")
                    .register(registry);
        }
    }
}
