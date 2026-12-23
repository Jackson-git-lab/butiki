package ci.butiki.payments.review;

import ci.butiki.payments.account.PlatformAccounts;
import ci.butiki.payments.webhook.JekoEventHandler;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * Un transfert déclaré jamais parti n'est plus suivi par aucune lecture planifiée : si le webhook qui l'annonce est
 * abandonné, l'équipe est alertée.
 */
@Component
class AbandonedWebhookHandler implements JekoEventHandler {

    private final TransferReviews reviews;

    AbandonedWebhookHandler(TransferReviews reviews) {
        this.reviews = reviews;
    }

    @Override
    public String event() {
        return "TRANSACTION_COMPLETED";
    }

    @Override
    public boolean handle(UUID shopId, JsonNode body) {
        return true;
    }

    @Override
    public void abandoned(UUID shopId, JsonNode body) {
        String reference = body.path("transactionDetails").path("reference").asString("");
        boolean platform = PlatformAccounts.INBOX_SHOP.equals(shopId);
        for (TransferKind kind : TransferKind.values()) {
            if ((kind == TransferKind.PLATFORM_PAYOUT) == platform) {
                reviews.declaredNotSent(kind, platform ? null : shopId, reference)
                        .ifPresent(targetId -> reviews.unreadable(kind, targetId, reference));
            }
        }
    }
}
