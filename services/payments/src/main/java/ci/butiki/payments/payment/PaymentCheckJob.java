package ci.butiki.payments.payment;

import java.time.Clock;
import java.time.ZoneOffset;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Relit chez Jèko les paiements dont l'heure est venue : un résultat arrive même sans webhook. Plusieurs instances se
 * partagent le travail ({@code FOR UPDATE SKIP LOCKED}).
 */
@Component
class PaymentCheckJob {

    private static final int BATCH = 20;

    private final Payments payments;
    private final PaymentStore store;
    private final PaymentProperties properties;
    private final PrivacyProperties privacy;
    private final Clock clock;

    PaymentCheckJob(
            Payments payments,
            PaymentStore store,
            PaymentProperties properties,
            PrivacyProperties privacy,
            Clock clock) {
        this.payments = payments;
        this.store = store;
        this.properties = properties;
        this.privacy = privacy;
        this.clock = clock;
    }

    @Scheduled(
            fixedDelayString = "${butiki.payments.request.poll-delay:5s}",
            initialDelayString = "${butiki.payments.request.poll-delay:5s}")
    void checkDue() {
        for (int i = 0; i < BATCH && payments.processDue(); i++) {
            // Un paiement à la fois : la réservation ne court que pendant ses propres appels.
        }
    }

    @Scheduled(fixedDelayString = "1h", initialDelayString = "1m")
    void erasePayerNumbers() {
        store.erasePayerNumbers(clock.instant().minus(properties.request().payerNumberRetention()));
    }

    @Scheduled(fixedDelayString = "24h", initialDelayString = "5m")
    void anonymizePayers() {
        store.anonymizePayers(clock.instant()
                .atZone(ZoneOffset.UTC)
                .minus(privacy.payerTraceRetention())
                .toInstant());
    }
}
