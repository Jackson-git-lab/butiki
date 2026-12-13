package ci.butiki.payments.payout;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** Un reversement vu par le propriétaire de la boutique ; aucun numéro ni identifiant de Jèko. */
record PayoutResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID orderId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String orderNumber,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long amount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String currency,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PayoutStatus status,

        @Schema(nullable = true, description = "Cause, quand le statut est BLOCKED")
        BlockedReason blockedReason,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,
        @Schema(nullable = true) Instant paidAt) {

    static PayoutResponse of(Payout p) {
        return new PayoutResponse(
                p.id, p.orderId, p.orderNumber, p.amount, p.currency, p.status, p.blockedReason, p.createdAt, p.paidAt);
    }
}
