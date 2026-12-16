package ci.butiki.payments.refund;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Un remboursement vu par le propriétaire de la boutique ; aucun numéro ni identifiant de Jèko. */
record RefundResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID orderId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String orderNumber,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long amount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String currency,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) RefundMode mode,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) RefundStatus status,

        @Schema(nullable = true, description = "Cause, quand le statut est BLOCKED")
        RefundBlockedReason blockedReason,

        @Schema(nullable = true, description = "Jour déclaré, pour DECLARED_BY_MERCHANT")
        LocalDate declaredOn,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,
        @Schema(nullable = true) Instant completedAt) {

    static RefundResponse of(Refund r) {
        return new RefundResponse(
                r.id,
                r.orderId,
                r.orderNumber,
                r.amount,
                r.currency,
                r.mode,
                r.status,
                r.blockedReason,
                r.declaredOn,
                r.createdAt,
                r.completedAt);
    }
}
