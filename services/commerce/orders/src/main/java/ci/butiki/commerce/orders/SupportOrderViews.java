package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Ce que le support voit d'une commande : le téléphone du client est toujours masqué, le quartier et le repère de
 * livraison ne sortent pas.
 */
final class SupportOrderViews {

    private SupportOrderViews() {}

    record SupportOrderSearch(
            @Schema(description = "Limite la recherche à une boutique ; obligatoire avec number")
            UUID shopId,

            @Schema(description = "Numéro de commande, avec shopId")
            String number,

            @Schema(description = "Numéro de téléphone complet du client, sans number")
            String phone) {}

    record SupportOrderSummary(
            @Schema(requiredMode = RequiredMode.REQUIRED) UUID shopId,
            String shopName,
            @Schema(requiredMode = RequiredMode.REQUIRED) UUID id,
            @Schema(requiredMode = RequiredMode.REQUIRED) String number,
            @Schema(requiredMode = RequiredMode.REQUIRED) OrderStatus status,
            @Schema(requiredMode = RequiredMode.REQUIRED) PaymentMethod paymentMethod,
            @Schema(requiredMode = RequiredMode.REQUIRED) Instant createdAt,
            @Schema(requiredMode = RequiredMode.REQUIRED) long totalAmount,
            @Schema(requiredMode = RequiredMode.REQUIRED) String currency,
            String customerName,

            @Schema(description = "Masqué ; absent si le client a été effacé")
            String maskedPhone) {}

    record SupportOrderList(
            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Les plus récentes d'abord, 50 au plus")
            List<SupportOrderSummary> items) {}

    record SupportOrderLine(
            @Schema(requiredMode = RequiredMode.REQUIRED) String productName,
            String variantLabel,
            @Schema(requiredMode = RequiredMode.REQUIRED) int quantity,
            @Schema(requiredMode = RequiredMode.REQUIRED) long unitPriceAmount) {}

    record SupportOrderChange(
            OrderStatus from,
            @Schema(requiredMode = RequiredMode.REQUIRED) OrderStatus to,
            @Schema(requiredMode = RequiredMode.REQUIRED) Actor actor,
            @Schema(requiredMode = RequiredMode.REQUIRED) Instant changedAt) {}

    record SupportOrderDetail(
            @Schema(requiredMode = RequiredMode.REQUIRED) SupportOrderSummary summary,
            DeliveryQuote.Method deliveryMethod,

            @Schema(description = "Commune de livraison à domicile")
            String deliveryArea,

            @Schema(requiredMode = RequiredMode.REQUIRED) List<SupportOrderLine> lines,
            @Schema(requiredMode = RequiredMode.REQUIRED) long subtotalAmount,
            @Schema(requiredMode = RequiredMode.REQUIRED) long deliveryAmount,
            @Schema(requiredMode = RequiredMode.REQUIRED) long discountAmount,
            @Schema(requiredMode = RequiredMode.REQUIRED) List<SupportOrderChange> history) {}
}
