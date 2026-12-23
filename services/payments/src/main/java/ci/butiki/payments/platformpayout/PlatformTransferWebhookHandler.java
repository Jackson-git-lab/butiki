package ci.butiki.payments.platformpayout;

import ci.butiki.payments.account.PlatformAccounts;
import ci.butiki.payments.webhook.JekoEventHandler;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** {@code TRANSACTION_COMPLETED} du compte de Butiki : repère un transfert que l'équipe a déclaré jamais parti. */
@Component
class PlatformTransferWebhookHandler implements JekoEventHandler {

    private final PlatformPayouts payouts;

    PlatformTransferWebhookHandler(PlatformPayouts payouts) {
        this.payouts = payouts;
    }

    @Override
    public String event() {
        return "TRANSACTION_COMPLETED";
    }

    @Override
    public boolean handle(UUID shopId, JsonNode body) {
        return !PlatformAccounts.INBOX_SHOP.equals(shopId)
                || payouts.notified(
                        body.path("transactionDetails").path("reference").asString(""));
    }
}
