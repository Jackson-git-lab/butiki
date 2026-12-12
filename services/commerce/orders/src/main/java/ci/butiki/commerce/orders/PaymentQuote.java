package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;

/** Ce que le client paierait avec un moyen de paiement. */
public record PaymentQuote(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PaymentMethod method,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long feeAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long payableAmount) {}
