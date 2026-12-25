package ci.butiki.payments.reconciliation;

import ci.butiki.payments.account.MerchantKeys;
import ci.butiki.payments.account.PlatformAccounts;
import ci.butiki.payments.jeko.JekoMerchant;
import ci.butiki.payments.jeko.MerchantKey;
import ci.butiki.payments.jeko.StatementLine;
import ci.butiki.payments.reconciliation.StatementComparison.Expected;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Rapprochement quotidien avec les relevés de Jèko, magasin par magasin : ceux des commerçants et ceux de Butiki. Les
 * écarts vont au journal ({@code payments.statement_gaps}), à la jauge et au journal d'erreurs ; aucun paiement,
 * reversement ni remboursement n'est corrigé, aucun argent n'est envoyé. Un relevé illisible ne conclut rien.
 *
 * <p>Lancé par {@code cron}, sur son propre fil : la lecture de tous les magasins est longue et ne doit pas retenir les
 * tâches à délai fixe. Deux instances qui le lancent ensemble écrivent les mêmes écarts.
 */
@Component
class StatementReconciliation implements MeterBinder {

    private static final Logger LOG = LoggerFactory.getLogger(StatementReconciliation.class);

    /** Jèko refuse une période de plus de 90 jours. */
    private static final int MAX_DAYS = 89;

    static final String LAST_FINISHED = "select extract(epoch from max(finished_at)) from payments.statement_runs";
    static final String LAST_UNREAD = """
            select accounts_unread from payments.statement_runs order by finished_at desc limit 1
            """;

    private final JekoMerchant jeko;
    private final MerchantKeys merchants;
    private final PlatformAccounts platforms;
    private final StatementStore store;
    private final ReconciliationProperties settings;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    /** Tient lieu de dernier passage tant qu'il n'y en a aucun. */
    private final Instant startedAt;

    StatementReconciliation(
            JekoMerchant jeko,
            MerchantKeys merchants,
            PlatformAccounts platforms,
            StatementStore store,
            ReconciliationProperties settings,
            JdbcTemplate jdbc,
            Clock clock) {
        this.jeko = jeko;
        this.merchants = merchants;
        this.platforms = platforms;
        this.store = store;
        this.settings = settings;
        this.jdbc = jdbc;
        this.clock = clock;
        this.startedAt = clock.instant();
    }

    @Scheduled(cron = "${butiki.payments.reconciliation.statement-cron:0 15 4 * * *}")
    void scheduled() {
        try {
            run();
        } catch (RuntimeException e) {
            LOG.error("Rapprochement des relevés impossible : {}", e.toString());
        }
    }

    /**
     * @param read magasins dont le relevé a été comparé
     * @param unread magasins à relire au prochain passage
     */
    record Run(int read, int unread) {}

    Run run() {
        Instant started = clock.instant();
        int read = 0;
        int unread = 0;
        for (var shopId : merchants.shopsWithStore()) {
            if (reconcile(
                    shopId.toString(),
                    () -> merchants.find(shopId).orElseThrow().key(),
                    (since, lines) -> store.ofShop(shopId, since, lines))) {
                read++;
            } else {
                unread++;
            }
        }
        for (String country : platforms.countries()) {
            if (reconcile(
                    country,
                    () -> platforms.find(country).orElseThrow().key(),
                    (since, lines) -> store.ofPlatform(country, since, lines))) {
                read++;
            } else {
                unread++;
            }
        }
        store.saveRun(started, clock.instant(), read, unread);
        long open = store.openCount();
        if (open > 0 || unread > 0) {
            LOG.error(
                    "Relevés Jèko : {} écart(s) ouvert(s), {} magasin(s) illisible(s) sur {}",
                    open,
                    unread,
                    read + unread);
        } else {
            LOG.info("Relevés Jèko : rien à signaler ({} magasin(s))", read);
        }
        return new Run(read, unread);
    }

    /** @param account boutique ou pays du compte de Butiki */
    private boolean reconcile(
            String account,
            Supplier<MerchantKey> key,
            BiFunction<Instant, List<StatementLine>, List<Expected>> expected) {
        try {
            Instant now = clock.instant();
            Instant from = now.minus(settings.statementWindow());
            Instant oldest = store.oldestOpen(account);
            if (oldest != null && oldest.isBefore(from)) {
                from = oldest;
            }
            LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
            // Un jour de marge pour les fuseaux et les horloges.
            LocalDate start = LocalDate.ofInstant(from, ZoneOffset.UTC).minusDays(1);
            if (start.isBefore(today.minusDays(MAX_DAYS))) {
                start = today.minusDays(MAX_DAYS);
            }
            List<StatementLine> lines = jeko.statement(key.get(), start);
            Instant completeSince =
                    start.atStartOfDay(ZoneOffset.UTC).toInstant().plus(1, ChronoUnit.DAYS);
            var gaps = StatementComparison.gaps(
                    lines, expected.apply(completeSince, lines), now.minus(settings.statementGrace()), completeSince);
            for (StatementGap gap : store.record(account, gaps, completeSince, now)) {
                LOG.error("Écart avec le relevé Jèko, magasin {} : {}", account, gap);
            }
            return true;
        } catch (RuntimeException e) {
            LOG.warn("Relevé Jèko du magasin {} illisible : {}", account, e.toString());
            return false;
        } finally {
            pause();
        }
    }

    private void pause() {
        try {
            Thread.sleep(settings.statementPause());
        } catch (InterruptedException e) {
            // Arrêt du service : le passage suivant reprendra.
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Rapprochement des relevés interrompu", e);
        }
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        gauge(registry, "gaps", "Écarts ouverts avec les relevés de Jèko", self -> self.store.openCount());
        gauge(registry, "unread", "Magasins illisibles au dernier passage", self -> self.lastUnread());
        gauge(
                registry,
                "last.run",
                "Date du dernier rapprochement des relevés (secondes depuis 1970)",
                self -> self.lastFinished());
    }

    private double lastUnread() {
        return jdbc.queryForList(LAST_UNREAD, Long.class).stream().findFirst().orElse(0L);
    }

    private double lastFinished() {
        Double last = jdbc.queryForObject(LAST_FINISHED, Double.class);
        return last == null ? startedAt.getEpochSecond() : last;
    }

    private void gauge(
            MeterRegistry registry, String name, String description, ToDoubleFunction<StatementReconciliation> value) {
        Gauge.builder("butiki.payments.reconciliation.statement." + name, this, value)
                .description(description)
                .register(registry);
    }
}
