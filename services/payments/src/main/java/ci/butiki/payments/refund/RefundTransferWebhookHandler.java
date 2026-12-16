package ci.butiki.payments.refund;

import ci.butiki.payments.webhook.JekoEventHandler;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** {@code TRANSACTION_COMPLETED} : relit sans attendre le remboursement désigné, s'il y en a un. */
@Component
class RefundTransferWebhookHandler implements JekoEventHandler {

    private final Refunds refunds;

    RefundTransferWebhookHandler(Refunds refunds) {
        this.refunds = refunds;
    }

    @Override
    public String event() {
        return "TRANSACTION_COMPLETED";
    }

    @Override
    public boolean handle(UUID shopId, JsonNode body) {
        JsonNode details = body.path("transactionDetails");
        return refunds.notified(
                shopId,
                details.path("reference").asString(""),
                details.path("id").asString(""));
    }
}
