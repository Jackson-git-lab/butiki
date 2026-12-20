package ci.butiki.commerce.subscriptions;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/**
 * Échéance à payer en ligne. Le jeton ouvre la page de paiement de Paiements, qui donne l'état de la demande et la
 * page de Wave ; les montants sont en unités mineures de la devise.
 *
 * @param status {@code OPEN} (à payer), {@code PAID} ou {@code CANCELLED} (remplacée par une période plus récente)
 * @param paidAt date du paiement ; {@code null} tant que l'échéance n'est pas payée
 */
public record CheckoutResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID chargeId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String paymentToken,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long grossAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long feeAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String currency,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant periodStart,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant periodEnd,
        Instant paidAt) {}
