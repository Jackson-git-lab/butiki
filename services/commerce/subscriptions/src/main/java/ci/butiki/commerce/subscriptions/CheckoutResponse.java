package ci.butiki.commerce.subscriptions;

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
        UUID chargeId,
        String status,
        String paymentToken,
        long grossAmount,
        long feeAmount,
        String currency,
        Instant periodStart,
        Instant periodEnd,
        Instant paidAt) {}
