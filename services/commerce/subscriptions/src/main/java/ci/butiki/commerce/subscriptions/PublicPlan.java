package ci.butiki.commerce.subscriptions;

/**
 * Une offre pour un pays, en unités mineures de sa devise.
 *
 * @param available {@code false} : pas de prix dans la devise de ce pays
 * @param maxStaff {@code null} : pas de plafond
 * @param feeAmount frais de paiement ; {@code null} si le pays ne peut pas payer en ligne
 * @param grossAmount total payé, frais compris ; {@code null} comme {@code feeAmount}
 */
public record PublicPlan(
        String code,
        String name,
        int maxProducts,
        Integer maxStaff,
        int periodMonths,
        boolean available,
        String currency,
        Long amount,
        Long feeAmount,
        Long grossAmount) {}
