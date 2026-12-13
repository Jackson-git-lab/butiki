package ci.butiki.payments.payout;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Traite les reversements dont l'heure est venue : envois différés, renvois et lectures. Plusieurs instances se
 * partagent le travail ({@code FOR UPDATE SKIP LOCKED}).
 */
@Component
class PayoutJob {

    private static final int BATCH = 20;

    private final Payouts payouts;

    PayoutJob(Payouts payouts) {
        this.payouts = payouts;
    }

    @Scheduled(
            fixedDelayString = "${butiki.payments.payout.poll-delay:5s}",
            initialDelayString = "${butiki.payments.payout.poll-delay:5s}")
    void processDue() {
        for (int i = 0; i < BATCH && payouts.processDue(); i++) {
            // Un reversement à la fois : la réservation ne court que pendant ses propres appels.
        }
    }
}
