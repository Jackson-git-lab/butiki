package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * Commande telle que la vitrine l'envoie. Aucun prix n'est lu ici : les montants du corps ne servent qu'à vérifier
 * que le client a vu les mêmes que ceux que le serveur recalcule.
 *
 * @param cartId panier à vider une fois la commande passée
 * @param expectedPayableAmount montant à payer que le client a vu (articles après remise, livraison et frais de
 *     paiement)
 * @param promoCode code promo saisi par le client ; facultatif
 * @param smsConsentVersion version du libellé de la case « offres par SMS » que le client a vue ; gardée comme preuve
 *     du consentement, seulement s'il est donné ; facultatif
 */
public record PlaceOrderRequest(
        @NotBlank @Size(max = 63) String shopSlug,
        @NotNull UUID cartId,
        @NotEmpty @Size(max = Carts.MAX_LINES) List<@NotNull @Valid OrderItemRequest> lines,
        @NotNull @Valid OrderBuyerRequest customer,
        @NotNull @Valid OrderDeliveryRequest delivery,
        @NotNull PaymentMethod paymentMethod,
        @NotNull @PositiveOrZero Long expectedPayableAmount,
        boolean smsMarketingConsent,
        @Size(max = 64) String promoCode,
        @Pattern(regexp = "[A-Za-z0-9._-]{1,40}") String smsConsentVersion) {

    public PlaceOrderRequest(
            String shopSlug,
            UUID cartId,
            List<OrderItemRequest> lines,
            OrderBuyerRequest customer,
            OrderDeliveryRequest delivery,
            PaymentMethod paymentMethod,
            Long expectedPayableAmount,
            boolean smsMarketingConsent,
            String promoCode) {
        this(
                shopSlug,
                cartId,
                lines,
                customer,
                delivery,
                paymentMethod,
                expectedPayableAmount,
                smsMarketingConsent,
                promoCode,
                null);
    }

    public PlaceOrderRequest(
            String shopSlug,
            UUID cartId,
            List<OrderItemRequest> lines,
            OrderBuyerRequest customer,
            OrderDeliveryRequest delivery,
            PaymentMethod paymentMethod,
            Long expectedPayableAmount,
            boolean smsMarketingConsent) {
        this(
                shopSlug,
                cartId,
                lines,
                customer,
                delivery,
                paymentMethod,
                expectedPayableAmount,
                smsMarketingConsent,
                null,
                null);
    }

    /**
     * @param variantId déclinaison choisie ; null pour un produit simple
     * @param seenPriceAmount prix unitaire que le client a vu
     */
    public record OrderItemRequest(
            @NotNull UUID productId,
            UUID variantId,

            @Min(1) @Max(Carts.MAX_QUANTITY) @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int quantity,

            @NotNull @PositiveOrZero Long seenPriceAmount) {}

    public record OrderBuyerRequest(
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Size(max = 40) String phone) {}

    /**
     * @param area commune, la même clé que {@code area} du panier ; obligatoire à domicile
     * @param district quartier, obligatoire à domicile
     * @param landmark repère pour le livreur
     * @param pickupPointId point choisi pour un retrait ; ignoré à domicile
     */
    public record OrderDeliveryRequest(
            @NotNull DeliveryQuote.Method method,
            @Size(max = 200) String area,
            @Size(max = 200) String district,

            @Schema(description = "Repère pour le livreur") @Size(max = 400)
            String landmark,

            @Schema(description = "Point de retrait choisi, obligatoire s'il y en a plusieurs")
            UUID pickupPointId) {

        public OrderDeliveryRequest(DeliveryQuote.Method method, String area, String district, String landmark) {
            this(method, area, district, landmark, null);
        }
    }
}
