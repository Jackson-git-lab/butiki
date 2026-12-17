package ci.butiki.jekosim;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("jeko-sim")
public record SimProperties(
        String publicUrl,
        Partner partner,
        Webhook webhook,
        FeeCatalog feeCatalog,
        Platform platform,
        int defaultFeeBps,
        Duration transferDelay) {

    public record Partner(String keyId, String key) {}

    public record Webhook(String url, List<Duration> retryDelays, Duration timeout) {}

    /**
     * Magasin de Butiki, créé au démarrage et après chaque remise à zéro : il encaisse les abonnements des
     * commerçants. Sa clé et son secret de webhook sont fixes, pour être donnés tels quels à Paiements.
     *
     * @param webhookUrl adresse abonnée pour ses webhooks (HTTPS, comme chez Jèko)
     */
    public record Platform(
            boolean enabled,
            String businessId,
            String storeId,
            String keyId,
            String key,
            String webhookSecret,
            String webhookUrl) {}

    public record FeeCatalog(String id, int cashInBps, int cashOutBps) {}
}
