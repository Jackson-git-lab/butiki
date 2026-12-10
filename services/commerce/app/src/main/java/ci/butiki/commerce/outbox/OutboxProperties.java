package ci.butiki.commerce.outbox;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Réglages du relais outbox ({@code butiki.outbox.*}).
 *
 * @param tables tables outbox des modules, {@code schéma.table}
 * @param exchange exchange RabbitMQ des événements de Commerce
 * @param batchSize événements publiés par transaction
 * @param pollInterval délai entre deux passages, et première attente après un échec
 * @param maxBackoff attente maximale entre deux essais quand RabbitMQ ne répond pas
 * @param confirmTimeout attente maximale des confirmations de RabbitMQ pour un lot
 */
@ConfigurationProperties("butiki.outbox")
record OutboxProperties(
        List<String> tables,
        @DefaultValue("butiki.commerce") String exchange,
        @DefaultValue("100") int batchSize,
        @DefaultValue("1s") Duration pollInterval,
        @DefaultValue("1m") Duration maxBackoff,
        @DefaultValue("5s") Duration confirmTimeout) {}
