package ci.butiki.notifications;

import ci.butiki.notifications.contact.MerchantContacts;
import ci.butiki.notifications.contact.OrderContacts;
import ci.butiki.notifications.dispatch.OutgoingMessageStore;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties(NotificationsProperties.class)
class NotificationsConfiguration {

    private static final Logger LOG = LoggerFactory.getLogger(NotificationsConfiguration.class);

    /** Les files mortes surveillées : une alerte si l'une d'elles n'est pas vide. */
    private static final String[] DEAD_LETTER_QUEUES = {
        "notifications.order-created.dlq",
        "notifications.order-status.dlq",
        "notifications.payouts.dlq",
        "notifications.payment-ready.dlq",
        "notifications.customer-erased.dlq"
    };

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    NotificationsMetrics notificationsMetrics(MeterRegistry registry) {
        return new NotificationsMetrics(registry);
    }

    @Bean
    OrderContacts orderContacts(JdbcTemplate jdbc) {
        return new OrderContacts(jdbc);
    }

    @Bean
    MerchantContacts merchantContacts(JdbcTemplate jdbc) {
        return new MerchantContacts(jdbc);
    }

    @Bean
    RecipientHasher recipientHasher(NotificationsProperties properties) {
        return new RecipientHasher(properties.recipientHashKey());
    }

    /**
     * Jauges : âge (en secondes) du plus ancien message en attente, par canal, et messages dans chaque file morte.
     * Le retard grandit quand un fournisseur est en panne ; une file morte non vide demande un rejeu à la main.
     */
    @Bean
    MeterBinder notificationsGauges(OutgoingMessageStore store, AmqpAdmin admin, Clock clock) {
        return registry -> bindGauges(registry, store, admin, clock);
    }

    private static void bindGauges(MeterRegistry registry, OutgoingMessageStore store, AmqpAdmin admin, Clock clock) {
        for (Channel channel : Channel.values()) {
            Gauge.builder("butiki.notifications.pending", () -> store.oldestPendingAgeSeconds(channel, clock.instant()))
                    .tag("channel", channel.name().toLowerCase())
                    .description("Âge en secondes du plus ancien message en attente d'envoi")
                    .register(registry);
        }
        for (String queue : DEAD_LETTER_QUEUES) {
            Supplier<Double> depth = cached(Duration.ofSeconds(30), clock, () -> deadLetterDepth(admin, queue));
            Gauge.builder("butiki.notifications.dlq", () -> depth.get())
                    .tag("queue", queue)
                    .description("Messages dans la file morte")
                    .register(registry);
        }
    }

    private static double deadLetterDepth(AmqpAdmin admin, String queue) {
        QueueInformation info = admin.getQueueInfo(queue);
        return info == null ? 0 : info.getMessageCount();
    }

    /** Garde la dernière valeur pendant {@code ttl} ; si RabbitMQ ne répond pas, renvoie la valeur précédente. */
    static Supplier<Double> cached(Duration ttl, Clock clock, Supplier<Double> source) {
        return new Supplier<>() {
            private double value;
            private Instant readAt = Instant.MIN;

            @Override
            public synchronized Double get() {
                Instant now = clock.instant();
                if (now.isBefore(readAt.plus(ttl))) {
                    return value;
                }
                try {
                    value = source.get();
                } catch (RuntimeException e) {
                    LOG.warn("Taille de la file morte illisible : {}", e.toString());
                }
                readAt = now;
                return value;
            }
        };
    }
}
