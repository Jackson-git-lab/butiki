package ci.butiki.commerce.subscriptions;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Tâche planifiée des abonnements : fin d'essai, échéance, grâce et pause. Toutes les instances la font ; chaque
 * boutique est prise avec {@code FOR UPDATE SKIP LOCKED}, une seule instance la traite. Les dates viennent de la
 * base : un passage en retard donne le même résultat qu'un passage à l'heure.
 */
class SubscriptionScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(SubscriptionScheduler.class);
    private static final int BATCH = 100;

    private final Subscriptions subscriptions;

    SubscriptionScheduler(Subscriptions subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Scheduled(fixedDelayString = "${butiki.subscriptions.scheduler.interval:1m}")
    void run() {
        try {
            int changed = subscriptions.processDue(BATCH);
            if (changed > 0) {
                LOG.info("{} abonnement(s) avancé(s)", changed);
            }
        } catch (RuntimeException e) {
            LOG.warn("Passage des abonnements impossible : {}", e.toString());
        }
    }
}
