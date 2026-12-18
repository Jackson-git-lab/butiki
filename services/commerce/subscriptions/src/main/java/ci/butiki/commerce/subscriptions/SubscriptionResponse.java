package ci.butiki.commerce.subscriptions;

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
 */
public record SubscriptionResponse(
        SubscriptionStatus status,
        String planCode,
        String planName,
        Instant trialEndsAt,
        Instant currentPeriodStart,
        Instant currentPeriodEnd,
        Instant graceEndsAt,
        Instant pausedAt,
        boolean paymentAvailable,
        boolean publishable,
        Pricing pricing,
        OpenCharge openCharge,
        Quotas quotas) {

    /** Montants en unités mineures de la devise de la boutique. */
    public record Pricing(String currency, long amount, long feeAmount, long grossAmount) {}

    public record OpenCharge(
            UUID id, Instant periodStart, Instant periodEnd, long grossAmount, long feeAmount, String currency) {}

    /**
     * @param maxStaff {@code null} : pas de plafond
     */
    public record Quotas(Usage products, Integer maxStaff) {}

    public record Usage(long used, int max) {}
}
