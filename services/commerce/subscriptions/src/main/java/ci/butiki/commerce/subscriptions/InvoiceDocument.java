package ci.butiki.commerce.subscriptions;

import java.time.Instant;
import java.util.List;

/**
 * Tout ce qu'il faut pour dessiner une facture : l'instantané enregistré à l'émission. Le PDF se refait toujours à
 * partir de lui, jamais des données du jour.
 *
 */
record InvoiceDocument(
        String number,
        Instant issuedAt,
        Instant periodStart,
        Instant periodEnd,
        String currency,
        long total,
        InvoiceProperties.Seller seller,
        Buyer buyer,
        List<Line> lines) {

    /** Client : la boutique, son pays (fuseau des dates) et ses contacts, tels qu'ils étaient à l'émission. */
    record Buyer(String name, String country, String phone, String email) {}

    /** Ligne de facture ; les frais de paiement sont une ligne à part. */
    record Line(String label, long amount) {}
}
