package ci.butiki.payments.account;

import ci.butiki.payments.webhook.JekoEventHandler;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** {@code COMPLIANCE_VERIFICATION_COMPLETED} : relit la vérification en cours de la boutique. */
@Component
class ComplianceWebhookHandler implements JekoEventHandler {

    private final PaymentAccounts accounts;

    ComplianceWebhookHandler(PaymentAccounts accounts) {
        this.accounts = accounts;
    }

    @Override
    public String event() {
        return "COMPLIANCE_VERIFICATION_COMPLETED";
    }

    @Override
    public boolean handle(UUID shopId, JsonNode body) {
        // La vérification relue est celle du compte, pas celle que nomme le corps.
        return accounts.notified(shopId);
    }
}
