package ci.butiki.payments.risk;

import java.time.Instant;
import java.util.UUID;

/**
 * Ce que le moteur retient d'un événement. Numéro, nom et adresse y sont déjà des empreintes : rien ne circule en clair
 * après la lecture du message.
 */
record RiskEvent(
        UUID id,
        Kind kind,
        UUID shopId,
        Instant occurredAt,
        UUID orderId,
        UUID paymentId,
        String phoneHash,
        String nameHash,
        String ipHash,
        String paymentMethod,
        String reason,
        Long amount,
        String currency) {

    enum Kind {
        ORDER_CREATED,
        ORDER_CANCELLED,
        ORDER_REFUNDED,
        PAYMENT_FAILED,
        PAYMENT_CONFIRMED
    }
}
