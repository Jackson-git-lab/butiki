package ci.butiki.commerce.catalog;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param reservationTtl durée pendant laquelle le stock est gardé pour une commande à payer en ligne
 */
@ConfigurationProperties("butiki.stock")
public record StockProperties(
        @DefaultValue("15m") Duration reservationTtl,
        @DefaultValue Expiry expiry) {

    /**
     * @param enabled {@code false} coupe la tâche d'expiration
     * @param interval pause entre deux passages
     * @param batchSize réservations traitées par lot
     */
    public record Expiry(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("30s") Duration interval,
            @DefaultValue("50") int batchSize) {}
}
