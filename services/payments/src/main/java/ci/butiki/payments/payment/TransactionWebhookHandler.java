package ci.butiki.payments.payment;

import ci.butiki.payments.webhook.JekoEventHandler;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** {@code TRANSACTION_COMPLETED} : relit sans attendre le paiement désigné. */
@Component
class TransactionWebhookHandler implements JekoEventHandler {

    private final Payments payments;

    TransactionWebhookHandler(Payments payments) {
        this.payments = payments;
    }

    @Override
    public String event() {
        return "TRANSACTION_COMPLETED";
    }

    @Override
    public boolean handle(UUID shopId, JsonNode body) {
        JsonNode details = body.path("transactionDetails");
        return payments.notified(
                shopId,
                details.path("reference").asString(""),
                details.path("id").asString(""));
    }
}
