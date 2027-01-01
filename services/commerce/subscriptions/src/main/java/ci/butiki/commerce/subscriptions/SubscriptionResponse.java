package ci.butiki.commerce.subscriptions;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/**
 * Abonnement d'une boutique pour le back-office.
 *
 * @param paymentAvailable la boutique peut payer en ligne ; sinon son essai se prolonge et l'équipe peut enregistrer
 *     une période payée hors ligne
 * @param publishable l'abonnement permet de publier la boutique
 * @param pricing prix de l'offre et frais de paiement ; {@code null} sans paiement en ligne possible
 * @param openCharge échéance en attente de paiement, s'il y en a une
 * @param upcomingPrice prochain prix annoncé pour l'offre, s'il y en a un
 * @param teamIncluded l'offre payée comprend une équipe d'employés
 */
public record SubscriptionResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SubscriptionStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String planCode,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String planName,
        Instant trialEndsAt,
        Instant currentPeriodStart,
        Instant currentPeriodEnd,
        Instant graceEndsAt,
        Instant pausedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean paymentAvailable,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean publishable,
        Pricing pricing,
        OpenCharge openCharge,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Quotas quotas,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean teamIncluded,
        UpcomingPrice upcomingPrice) {

    /** Prix de l'offre à partir d'une date, frais de paiement non compris. */
    public record UpcomingPrice(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String currency,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long amount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant validFrom) {}

    /** Montants en unités mineures de la devise de la boutique. */
    public record Pricing(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String currency,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long amount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long feeAmount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long grossAmount) {}

    public record OpenCharge(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant periodStart,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant periodEnd,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long grossAmount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long feeAmount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String currency) {}

    /**
     * @param maxStaff {@code null} : pas de plafond
     */
    public record Quotas(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Usage products,

            Integer maxStaff) {}

    public record Usage(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long used,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int max) {}
}
