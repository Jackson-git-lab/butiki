package ci.butiki.payments.account;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Applique les nouveaux numéros dont la retenue est finie. */
@Component
class PayoutNumberJob {

    private static final Logger LOG = LoggerFactory.getLogger(PayoutNumberJob.class);
    private static final int BATCH = 20;

    private final PayoutNumberStore store;
    private final PayoutNumbers numbers;

    PayoutNumberJob(PayoutNumberStore store, PayoutNumbers numbers) {
        this.store = store;
        this.numbers = numbers;
    }

    @Scheduled(
            fixedDelayString = "${butiki.payments.payout-number.poll-delay:1m}",
            initialDelayString = "${butiki.payments.payout-number.poll-delay:1m}")
    void applyDue() {
        for (var shopId : store.due(BATCH)) {
            try {
                numbers.apply(shopId);
            } catch (RuntimeException e) {
                LOG.error("Nouveau numéro de la boutique {} non appliqué", shopId, e);
            }
        }
    }
}
