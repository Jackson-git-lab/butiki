package ci.butiki.payments.account;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Relit les vérifications d'identité en cours : le résultat arrive même sans webhook. */
@Component
class ComplianceCheckJob {

    private static final Logger LOG = LoggerFactory.getLogger(ComplianceCheckJob.class);
    private static final int BATCH = 20;

    private final MerchantAccountStore store;
    private final PaymentAccounts accounts;

    ComplianceCheckJob(MerchantAccountStore store, PaymentAccounts accounts) {
        this.store = store;
        this.accounts = accounts;
    }

    @Scheduled(
            fixedDelayString = "${butiki.payments.account.poll-delay:30s}",
            initialDelayString = "${butiki.payments.account.poll-delay:30s}")
    void checkPending() {
        for (var shopId : store.dueForCheck(BATCH)) {
            try {
                accounts.refresh(shopId);
            } catch (RuntimeException e) {
                LOG.error("Vérification de la boutique {} impossible", shopId, e);
            }
        }
    }
}
