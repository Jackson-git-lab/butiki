package ci.butiki.commerce.orders;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * La commande créée, telle que la vitrine l'affiche sur l'accusé de réception.
 *
 * @param nextAction ce que le client doit faire ensuite : rien pour le paiement à la livraison
 * @param trackingToken jeton du lien de suivi ({@code /suivi/{jeton}} sur le domaine de la boutique). Donné une seule
 *     fois, à la création : la base n'en garde que l'empreinte, un renvoi de la même clé d'idempotence ne le redonne
 *     pas (null)
 * @param discountAmount remise du code promo, déduite des articles ; 0 sans code
 * @param promoCode code promo utilisé ; absent sans code
 * @param totalAmount articles après remise et livraison, ce que reçoit le commerçant
 * @param payableAmount ce que paie le client : total et frais de paiement
 * @param paymentToken jeton de la page de paiement, seulement pour un paiement en ligne
 */
public record PlacedOrderResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String number,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OrderStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PaymentMethod paymentMethod,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PlacedOrderBuyer customer,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PlacedOrderDelivery delivery,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<PlacedOrderLine> lines,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long subtotalAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long deliveryAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long discountAmount,
        @JsonInclude(JsonInclude.Include.NON_NULL) String promoCode,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long totalAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long paymentFeeAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long payableAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String currency,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) NextAction nextAction,
        @JsonInclude(JsonInclude.Include.NON_NULL) String trackingToken,
        @JsonInclude(JsonInclude.Include.NON_NULL) String paymentToken) {

    public enum NextAction {
        NONE,
        /** Payer en ligne avec {@code paymentToken}. */
        PAY
    }

    public record PlacedOrderBuyer(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String name,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String phone) {}

    /** @param free livraison offerte */
    public record PlacedOrderDelivery(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            DeliveryQuote.Method method,

            String area,
            String district,
            String landmark,
            String zoneName,
            String delay,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long feeAmount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean free,

            @JsonInclude(JsonInclude.Include.NON_NULL) String pickupName,
            @JsonInclude(JsonInclude.Include.NON_NULL) String pickupAddress) {}

    public record PlacedOrderLine(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID productId,

            UUID variantId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String name,

            String variantLabel,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int quantity,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long unitPriceAmount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long totalAmount) {}

    /** La même commande sans le nom de l'acheteur ni son adresse : restent le numéro, les articles et les montants. */
    PlacedOrderResponse withoutIdentity() {
        return new PlacedOrderResponse(
                id,
                number,
                status,
                paymentMethod,
                createdAt,
                new PlacedOrderBuyer(null, customer.phone()),
                new PlacedOrderDelivery(
                        delivery.method(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        delivery.feeAmount(),
                        delivery.free(),
                        delivery.pickupName(),
                        delivery.pickupAddress()),
                lines,
                subtotalAmount,
                deliveryAmount,
                discountAmount,
                promoCode,
                totalAmount,
                paymentFeeAmount,
                payableAmount,
                currency,
                nextAction,
                trackingToken,
                paymentToken);
    }

    static PlacedOrderResponse of(Order order, String trackingToken, String paymentToken) {
        Customer customer = order.getCustomer();
        DeliveryAddress address = order.getDelivery();
        boolean home = address != null && address.getMethod() == DeliveryQuote.Method.HOME;
        var delivery = new PlacedOrderDelivery(
                address == null ? DeliveryQuote.Method.PICKUP : address.getMethod(),
                home ? address.getArea() : null,
                home ? address.getDistrict() : null,
                home ? address.getLandmark() : null,
                home ? address.getZoneName() : null,
                home ? address.getDelay() : null,
                order.getDeliveryAmount(),
                home && order.getDeliveryAmount() == 0,
                address == null ? null : address.getPickupName(),
                address == null ? null : address.getPickupAddress());
        return new PlacedOrderResponse(
                order.getId(),
                order.getNumber(),
                order.getStatus(),
                order.getPaymentMethod(),
                order.getCreatedAt(),
                new PlacedOrderBuyer(customer.name(), customer.phone()),
                delivery,
                order.getLines().stream()
                        .map(line -> new PlacedOrderLine(
                                line.getProductId(),
                                line.getVariantId(),
                                line.getProductName(),
                                line.getVariantLabel(),
                                line.getQuantity(),
                                line.getUnitPriceAmount(),
                                line.amount()))
                        .toList(),
                order.getSubtotalAmount(),
                order.getDeliveryAmount(),
                order.getDiscountAmount(),
                order.getPromoCode(),
                order.getTotalAmount(),
                order.getPaymentFeeAmount(),
                order.getPayableAmount(),
                order.getCurrency(),
                order.getPaymentMethod().isOnline() && order.getStatus() == OrderStatus.PENDING_PAYMENT
                        ? NextAction.PAY
                        : NextAction.NONE,
                trackingToken,
                paymentToken);
    }
}
