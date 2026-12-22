package ci.butiki.payments.risk;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tâches du moteur, isolées du flux de paiement : une erreur ici est journalisée et ne remonte jamais. Relecture des
 * paiements au montant divergent (déjà détectés par Paiements), jauges, puis chaque nuit les statistiques des boutiques
 * et la purge selon les durées de conservation.
 */
class RiskJob {

    private static final Logger LOG = LoggerFactory.getLogger(RiskJob.class);

    private final RiskStore store;
    private final RiskEngine engine;
    private final RiskProperties props;
    private final RiskMetrics metrics;
    private final TransactionTemplate transactions;
    private final ObjectProvider<AmqpAdmin> admin;
    private final Clock clock;

    RiskJob(
            RiskStore store,
            RiskEngine engine,
            RiskProperties props,
            RiskMetrics metrics,
            TransactionTemplate transactions,
            ObjectProvider<AmqpAdmin> admin,
            Clock clock) {
        this.store = store;
        this.engine = engine;
        this.props = props;
        this.metrics = metrics;
        this.transactions = transactions;
        this.admin = admin;
        this.clock = clock;
    }

    @Scheduled(
            fixedDelayString = "${butiki.risk.sweep-interval:5m}",
            initialDelayString = "${butiki.risk.sweep-initial-delay:1m}")
    void sweep() {
        try {
            mismatches();
            gauges();
        } catch (RuntimeException e) {
            LOG.warn("Relecture du moteur de risque impossible : {}", e.toString());
        }
    }

    @Scheduled(cron = "${butiki.risk.daily-cron:0 30 3 * * *}")
    void daily() {
        try {
            Instant now = clock.instant();
            int stats = store.refreshStats(now);
            int[] purged = store.purge(now, props);
            LOG.info(
                    "Risque : {} statistique(s) recalculée(s), purgé {} observation(s), {} signal(aux), {} dossier(s)",
                    stats,
                    purged[0],
                    purged[1],
                    purged[2]);
        } catch (RuntimeException e) {
            LOG.warn("Tâche quotidienne du moteur de risque en échec : {}", e.toString());
        }
    }

    /** AMOUNT_MISMATCH : le paiement porte déjà le statut ; un signal par commande, rejouable sans effet. */
    void mismatches() {
        RiskRule rule = RiskRule.AMOUNT_MISMATCH;
        if (!props.enabled(rule)) {
            return;
        }
        Instant now = clock.instant();
        for (RiskStore.MismatchedPayment p : store.mismatchedPayments(now.minus(props.sweepLookback()))) {
            var hit = new RiskHit(
                    rule,
                    SubjectType.ORDER,
                    p.orderId(),
                    props.points(rule),
                    Map.of("paidAmount", p.paid(), "expectedAmount", p.expected(), "threshold", props.threshold(rule)));
            transactions.executeWithoutResult(tx -> engine.apply(p.shopId(), List.of(hit), p.at()));
        }
    }

    void gauges() {
        for (RiskLevel level : RiskLevel.values()) {
            if (level != RiskLevel.NONE) {
                metrics.open(level, store.openCases(level).count());
            }
        }
        AmqpAdmin amqp = admin.getIfAvailable();
        if (amqp != null) {
            QueueInformation info = amqp.getQueueInfo(RiskMessaging.DEAD_LETTER_QUEUE);
            metrics.dlq(info == null ? 0 : info.getMessageCount());
            if (info != null && info.getMessageCount() > 0) {
                LOG.error(
                        "File morte {} non vide : {} message(s)",
                        RiskMessaging.DEAD_LETTER_QUEUE,
                        info.getMessageCount());
            }
        }
    }
}
