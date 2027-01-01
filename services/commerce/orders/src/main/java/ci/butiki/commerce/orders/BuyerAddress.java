package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;

/** Adresse de livraison saisie par l'acheteur sur l'une de ses commandes. */
public record BuyerAddress(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String area,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String district,
        String landmark) {}
