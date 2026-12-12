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
        int defaultFeeBps,
        Duration transferDelay) {

    public record Partner(String keyId, String key) {}

    public record Webhook(String url, String secret, List<Duration> retryDelays, Duration timeout) {}

    public record FeeCatalog(String id, int cashInBps, int cashOutBps) {}
}
