package ci.butiki.notifications.dispatch;

import java.time.Duration;
import java.util.List;
import java.util.function.DoubleSupplier;

/**
 * Délai avant le nouvel essai d'un envoi : 30 s, 2 min, 10 min, 30 min (puis 30 min), à ±20 % près pour que les
 * messages en échec ensemble ne repartent pas tous en même temps.
 */
public class RetryPolicy {

    private static final List<Duration> DELAYS =
            List.of(Duration.ofSeconds(30), Duration.ofMinutes(2), Duration.ofMinutes(10), Duration.ofMinutes(30));

    private static final double JITTER = 0.2;

    private final DoubleSupplier random;

    /** @param random tirage dans [0 ; 1[ (injecté pour les tests) */
    public RetryPolicy(DoubleSupplier random) {
        this.random = random;
    }

    /** @param failures nombre d'essais déjà comptés (au moins 1) */
    public Duration delay(int failures) {
        Duration base = DELAYS.get(Math.min(Math.max(failures, 1), DELAYS.size()) - 1);
        double factor = 1 + JITTER * (2 * random.getAsDouble() - 1);
        return Duration.ofMillis(Math.round(base.toMillis() * factor));
    }
}
