package ci.butiki.notifications;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.function.Supplier;

/** Compteurs et chronomètres du worker (préfixe {@code butiki.notifications}). */
public class NotificationsMetrics {

    private final MeterRegistry registry;

    public NotificationsMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /** @param outcome processed, duplicate, rejected ou ignored */
    public void event(String queue, String outcome) {
        registry.counter("butiki.notifications.events", "queue", queue, "outcome", outcome)
                .increment();
    }

    /** @param outcome sent, failed, fallback, expired ou skipped */
    public void message(Channel channel, String provider, String outcome) {
        registry.counter(
                        "butiki.notifications.messages",
                        "channel",
                        channel.name().toLowerCase(),
                        "provider",
                        provider,
                        "outcome",
                        outcome)
                .increment();
    }

    /** Mesure la durée d'un appel au fournisseur. */
    public <T> T timeSend(String provider, Supplier<T> call) {
        Timer timer = Timer.builder("butiki.notifications.send")
                .tag("provider", provider)
                .register(registry);
        return timer.record(call);
    }
}
