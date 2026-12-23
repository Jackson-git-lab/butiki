package ci.butiki.payments.reconciliation;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.ToDoubleFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Rapprochement quotidien : ce que Jèko a prélevé contre ce qui était prévu, les paiements que Commerce n'a pas
 * appliqués, les reversements et les remboursements qui attendent, et le virement
 * quotidien des abonnements vers Butiki. Il ne lit que Paiements, ne change rien, et peut
 * tourner sur toutes les instances. Les résultats sont des jauges ({@code butiki_payments_reconciliation_*}) et, s'il
 * y a une anomalie, une ligne d'erreur dans le journal.
 */
@Component
public class Reconciliation implements MeterBinder {

    private static final Logger LOG = LoggerFactory.getLogger(Reconciliation.class);

    static final String FEES = """
            select count(*) filter (where provider_fee_amount - fee_amount > ?) as over,
                   coalesce(sum(provider_fee_amount - fee_amount), 0) as gap,
                   count(*) filter (where provider_fee_amount is null) as unknown
            from payments.payments
            where status = 'SUCCEEDED' and updated_at >= ?
            """;

    static final String MISMATCHES = """
            select count(*) from payments.payments where status = 'AMOUNT_MISMATCH' and updated_at >= ?
            """;

    /** Aussi compté en direct pour l'équipe (administration des paiements). */
    public static final String ORPHANS = """
            select count(*) from payments.payments p
            where p.status = 'SUCCEEDED' and p.purpose = 'ORDER' and p.updated_at < ?
              and not exists (select 1 from payments.payouts o where o.shop_id = p.shop_id and o.payment_id = p.id)
              and not exists (select 1 from payments.refunds r where r.shop_id = p.shop_id and r.payment_id = p.id)
            """;

    /** L'âge est celui de l'essai ouvert : chaque relecture du résultat remet {@code updated_at} à l'heure. */
    static final String PAYOUTS = """
            select count(*) filter (where status = 'BLOCKED') as blocked,
                   count(*) filter (where status in ('SUBMITTING', 'SUBMITTED', 'UNKNOWN')
                       and exists (select 1 from payments.payout_attempts a
                                   where a.shop_id = o.shop_id and a.payout_id = o.id and a.status = 'OPEN'
                                     and a.created_at < ?)) as stuck
            from payments.payouts o
            """;

    static final String REFUNDS = """
            select count(*) filter (where status = 'BLOCKED') as blocked,
                   count(*) filter (where status in ('SUBMITTING', 'SUBMITTED', 'UNKNOWN') and attempt_started_at < ?) as stuck
            from payments.refunds
            """;

    /** Encaissements d'abonnement réussis qu'aucun virement quotidien ne couvre, après le délai de grâce. */
    static final String PLATFORM_UNSWEPT = """
            select count(*) from payments.payments p
            where p.status = 'SUCCEEDED' and p.purpose = 'SUBSCRIPTION' and p.merchant_amount > 0 and p.updated_at < ?
              and not exists (select 1 from payments.platform_payout_items i
                              where i.shop_id = p.shop_id and i.payment_id = p.id)
            """;

    static final String PLATFORM_PAYOUTS = """
            select count(*) filter (where status = 'BLOCKED') as blocked,
                   count(*) filter (where status in ('SUBMITTING', 'SUBMITTED', 'UNKNOWN')
                       and exists (select 1 from payments.platform_payout_attempts a
                                   where a.payout_id = o.id and a.status = 'OPEN' and a.created_at < ?)) as stuck,
                   count(*) filter (where status <> 'PAID_OUT' and created_at < ?) as late
            from payments.platform_payouts o
            """;

    /** Lu à chaque relevé, pas une fois par jour : une retenue du contact doit se voir tout de suite. */
    static final String PLATFORM_CONTACT_HELD = """
            select count(*) from payments.platform_accounts where payouts_hold_until > now()
            """;

    private final JdbcTemplate jdbc;
    private final ReconciliationProperties settings;
    private final Clock clock;
    private final AtomicReference<ReconciliationReport> last = new AtomicReference<>(ReconciliationReport.none());

    Reconciliation(JdbcTemplate jdbc, ReconciliationProperties settings, Clock clock) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.clock = clock;
    }

    @Scheduled(
            fixedDelayString = "${butiki.payments.reconciliation.interval:24h}",
            initialDelayString = "${butiki.payments.reconciliation.initial-delay:1m}")
    void scheduled() {
        try {
            run();
        } catch (RuntimeException e) {
            LOG.error("Rapprochement impossible : {}", e.toString());
        }
    }

    /** Lit la base, garde le résultat pour les jauges et l'alerte. */
    ReconciliationReport run() {
        Instant now = clock.instant();
        Timestamp since = Timestamp.from(now.minus(settings.window()));
        Timestamp grace = Timestamp.from(now.minus(settings.grace()));
        Timestamp stuck = Timestamp.from(now.minus(settings.stuckAfter()));

        long[] fees = jdbc.queryForObject(
                FEES,
                (rs, row) -> new long[] {rs.getLong("over"), rs.getLong("gap"), rs.getLong("unknown")},
                settings.feeTolerance(),
                since);
        long mismatches = jdbc.queryForObject(MISMATCHES, Long.class, since);
        long orphans = jdbc.queryForObject(ORPHANS, Long.class, grace);
        long[] payouts = jdbc.queryForObject(
                PAYOUTS, (rs, row) -> new long[] {rs.getLong("blocked"), rs.getLong("stuck")}, stuck);
        long[] refunds = jdbc.queryForObject(
                REFUNDS, (rs, row) -> new long[] {rs.getLong("blocked"), rs.getLong("stuck")}, stuck);

        long unswept =
                jdbc.queryForObject(PLATFORM_UNSWEPT, Long.class, Timestamp.from(now.minus(settings.platformGrace())));
        long[] platform = jdbc.queryForObject(
                PLATFORM_PAYOUTS,
                (rs, row) -> new long[] {rs.getLong("blocked"), rs.getLong("stuck"), rs.getLong("late")},
                stuck,
                Timestamp.from(now.minus(settings.platformGrace())));

        var report = new ReconciliationReport(
                now,
                fees[0],
                fees[1],
                fees[2],
                orphans,
                mismatches,
                payouts[0],
                payouts[1],
                refunds[0],
                refunds[1],
                unswept,
                platform[0],
                platform[1],
                platform[2]);
        last.set(report);
        if (report.anomalies()) {
            LOG.error("Rapprochement : anomalies à traiter {}", report);
        } else {
            LOG.info("Rapprochement : rien à signaler {}", report);
        }
        return report;
    }

    private double contactHeld() {
        try {
            return jdbc.queryForObject(PLATFORM_CONTACT_HELD, Long.class);
        } catch (RuntimeException e) {
            return Double.NaN;
        }
    }

    ReconciliationReport last() {
        return last.get();
    }

    /** Vide tant que cette instance n'a pas terminé de rapprochement. */
    public Optional<Instant> lastRunAt() {
        return Optional.of(last.get().at()).filter(at -> !at.equals(Instant.EPOCH));
    }

    /** Délai avant de tenir un paiement pour orphelin. */
    public Duration grace() {
        return settings.grace();
    }

    /** Âge à partir duquel un transfert sans résultat est tenu pour coincé. */
    public Duration stuckAfter() {
        return settings.stuckAfter();
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        gauge(
                registry,
                "fees.over",
                "Paiements dont les frais prélevés dépassent les frais attendus",
                r -> r.feesOver());
        gauge(registry, "fees.gap", "Frais prélevés moins frais attendus (unités mineures)", r -> r.feeGap());
        gauge(registry, "fees.unknown", "Paiements réussis sans frais prélevés connus", r -> r.feesUnknown());
        gauge(registry, "payments.orphan", "Paiements réussis ni reversés ni remboursés", r -> r.orphanPayments());
        gauge(registry, "payments.mismatch", "Paiements reçus pour un autre montant", r -> r.amountMismatches());
        gauge(registry, "payouts.blocked", "Reversements bloqués", r -> r.payoutsBlocked());
        gauge(registry, "payouts.stuck", "Reversements sans résultat depuis trop longtemps", r -> r.payoutsStuck());
        gauge(registry, "refunds.blocked", "Remboursements bloqués", r -> r.refundsBlocked());
        gauge(registry, "refunds.stuck", "Remboursements sans résultat depuis trop longtemps", r -> r.refundsStuck());
        gauge(
                registry,
                "platform.unswept",
                "Encaissements d'abonnement non virés vers Butiki depuis plus de 48 h",
                r -> r.platformUnswept());
        gauge(registry, "platform.payouts.blocked", "Virements vers Butiki bloqués", r -> r.platformPayoutsBlocked());
        gauge(
                registry,
                "platform.payouts.stuck",
                "Virements vers Butiki sans résultat depuis trop longtemps",
                r -> r.platformPayoutsStuck());
        gauge(
                registry,
                "platform.payouts.late",
                "Virements vers Butiki pas payés 48 h après leur création",
                r -> r.platformPayoutsLate());
        Gauge.builder("butiki.payments.reconciliation.platform.contact.held", this, Reconciliation::contactHeld)
                .description("Pays dont les virements vers Butiki sont retenus après un changement de numéro")
                .register(registry);
        gauge(
                registry,
                "last.run",
                "Date du dernier rapprochement (secondes depuis 1970)",
                r -> r.at().getEpochSecond());
    }

    private void gauge(
            MeterRegistry registry, String name, String description, ToDoubleFunction<ReconciliationReport> value) {
        Gauge.builder("butiki.payments.reconciliation." + name, last, report -> value.applyAsDouble(report.get()))
                .description(description)
                .register(registry);
    }
}
