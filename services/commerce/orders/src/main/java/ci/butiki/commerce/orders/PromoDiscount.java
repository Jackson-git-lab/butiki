package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Code promo appliqué à un panier. Le montant de la remise est dans {@code discountAmount} du panier.
 *
 * @param percentOff pourcentage, pour un code {@link PromoKind#PERCENT}
 * @param amountOff montant fixe, pour un code {@link PromoKind#FIXED}
 */
public record PromoDiscount(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String code,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PromoKind kind,
        Integer percentOff,
        Long amountOff) {

    static PromoDiscount of(PromoCode code) {
        return new PromoDiscount(code.getCode(), code.getKind(), code.getPercentOff(), code.getAmountOff());
    }
}
