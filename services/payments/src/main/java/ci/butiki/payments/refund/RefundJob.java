package ci.butiki.payments.refund;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Traite les remboursements dont l'heure est venue : envois différés, renvois et lectures. Plusieurs instances se
 * partagent le travail ({@code FOR UPDATE SKIP LOCKED}).
 */
@Component
class RefundJob {

    private static final int BATCH = 20;

    private final Refunds refunds;

    RefundJob(Refunds refunds) {
        this.refunds = refunds;
    }

    @Scheduled(
            fixedDelayString = "${butiki.payments.refund.poll-delay:5s}",
            initialDelayString = "${butiki.payments.refund.poll-delay:5s}")
    void processDue() {
        for (int i = 0; i < BATCH && refunds.processDue(); i++) {
            // Un remboursement à la fois : la réservation ne court que pendant ses propres appels.
        }
    }
}
