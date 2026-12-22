package ci.butiki.payments.risk;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Jauges {@code butiki_risk_cases_open{level}} et {@code butiki_risk_dlq}, mises à jour par la tâche planifiée (aucune
 * requête à chaque lecture des métriques), et compteur des règles déclenchées.
 */
class RiskMetrics {

    private final Map<RiskLevel, AtomicLong> open = new EnumMap<>(RiskLevel.class);
    private final AtomicLong dlq = new AtomicLong();
    private final MeterRegistry registry;

    RiskMetrics(MeterRegistry registry) {
        this.registry = registry;
        for (RiskLevel level : RiskLevel.values()) {
            if (level != RiskLevel.NONE) {
                AtomicLong value = new AtomicLong();
                open.put(level, value);
                Gauge.builder("butiki.risk.cases.open", value, AtomicLong::get)
                        .tag("level", level.name())
                        .description("Dossiers de risque ouverts, par palier")
                        .register(registry);
            }
        }
        Gauge.builder("butiki.risk.dlq", dlq, AtomicLong::get)
                .description("Messages dans la file morte du moteur de risque")
                .register(registry);
    }

    void open(RiskLevel level, long count) {
        AtomicLong value = open.get(level);
        if (value != null) {
            value.set(count);
        }
    }

    void dlq(long depth) {
        dlq.set(depth);
    }

    void hit(RiskRule rule) {
        Counter.builder("butiki.risk.signals")
                .tag("rule", rule.name())
                .description("Règles de risque déclenchées")
                .register(registry)
                .increment();
    }

    void hold() {
        Counter.builder("butiki.risk.holds")
                .description("Retenues de reversement posées par le moteur")
                .register(registry)
                .increment();
    }

    void flagged(RiskLevel level) {
        Counter.builder("butiki.risk.flagged")
                .tag("level", level.name())
                .description("Alertes de risque publiées pour le commerçant")
                .register(registry)
                .increment();
    }
}
