package ci.butiki.payments.platformpayout;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Prépare le virement du jour à l'heure locale de chaque compte, puis traite les virements dont l'heure est venue.
 * Plusieurs instances se partagent le travail : la préparation est sérialisée en base, le traitement réserve chaque
 * ligne ({@code FOR UPDATE SKIP LOCKED}).
 */
@Component
class PlatformPayoutJob {

    private static final Logger LOG = LoggerFactory.getLogger(PlatformPayoutJob.class);
    private static final int BATCH = 20;

    private final PlatformPayouts payouts;

    PlatformPayoutJob(PlatformPayouts payouts) {
        this.payouts = payouts;
    }

    @Scheduled(
            fixedDelayString = "${butiki.payments.platform-payout.plan-delay:1m}",
            initialDelayString = "${butiki.payments.platform-payout.plan-delay:1m}")
    void plan() {
        try {
            payouts.planDue();
        } catch (RuntimeException e) {
            LOG.error("Virement quotidien non préparé", e);
        }
    }

    @Scheduled(
            fixedDelayString = "${butiki.payments.platform-payout.poll-delay:5s}",
            initialDelayString = "${butiki.payments.platform-payout.poll-delay:5s}")
    void processDue() {
        for (int i = 0; i < BATCH && payouts.processDue(); i++) {
            // Un virement à la fois : la réservation ne court que pendant ses propres appels.
        }
    }
}
