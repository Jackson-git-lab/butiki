package ci.butiki.payments.payout;

import ci.butiki.payments.webhook.JekoEventHandler;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** {@code TRANSACTION_COMPLETED} : relit sans attendre le reversement désigné. */
@Component
class TransferWebhookHandler implements JekoEventHandler {

    private final Payouts payouts;

    TransferWebhookHandler(Payouts payouts) {
        this.payouts = payouts;
    }

    @Override
    public String event() {
        return "TRANSACTION_COMPLETED";
    }

    @Override
    public boolean handle(UUID shopId, JsonNode body) {
        JsonNode details = body.path("transactionDetails");
        return payouts.notified(
                shopId,
                details.path("reference").asString(""),
                details.path("id").asString(""));
    }
}
