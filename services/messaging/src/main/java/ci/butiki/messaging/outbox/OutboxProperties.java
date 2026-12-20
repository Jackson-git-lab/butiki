package ci.butiki.messaging.outbox;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Réglages du relais outbox ({@code butiki.outbox.*}).
 *
 * @param tables tables outbox du service, {@code schéma.table}
 * @param exchange exchange RabbitMQ des événements du service, ex. {@code butiki.commerce}
 * @param batchSize événements publiés par transaction
 * @param pollInterval délai entre deux passages, et première attente après un échec
 * @param maxBackoff attente maximale entre deux essais quand RabbitMQ ne répond pas
 * @param confirmTimeout attente maximale des confirmations de RabbitMQ pour un lot
 * @param retention durée pendant laquelle un événement publié est gardé avant purge
 * @param purgeInterval délai entre deux purges des événements publiés
 * @param purgeBatchSize événements supprimés par transaction de purge
 */
@ConfigurationProperties("butiki.outbox")
record OutboxProperties(
        List<String> tables,
        String exchange,
        @DefaultValue("100") int batchSize,
        @DefaultValue("1s") Duration pollInterval,
        @DefaultValue("1m") Duration maxBackoff,
        @DefaultValue("5s") Duration confirmTimeout,
        @DefaultValue("7d") Duration retention,
        @DefaultValue("1h") Duration purgeInterval,
        @DefaultValue("1000") int purgeBatchSize) {}
