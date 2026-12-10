package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Frais de livraison d'un panier, calculés par Commerce.
 *
 * @param area commune choisie (livraison à domicile), null pour un retrait
 * @param zoneName zone de la commune
 * @param free livraison offerte grâce au montant des articles
 */
public record DeliveryQuote(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Method method,
        String area,
        String zoneName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long feeAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean free,
        String delay) {

    public enum Method {
        HOME,
        PICKUP
    }
}
