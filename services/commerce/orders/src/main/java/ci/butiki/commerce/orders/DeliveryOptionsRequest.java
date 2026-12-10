package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Options de livraison de la boutique.
 *
 * @param pickup retrait gratuit à la boutique
 * @param cashOnDelivery le client peut payer le livreur
 * @param freeShippingFromAmount livraison offerte à partir de ce montant d'articles ; null : jamais
 */
public record DeliveryOptionsRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean pickup,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean cashOnDelivery,
        @Schema(example = "30000") Long freeShippingFromAmount) {}
