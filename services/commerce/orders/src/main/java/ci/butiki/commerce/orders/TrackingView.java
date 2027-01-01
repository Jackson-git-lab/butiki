package ci.butiki.commerce.orders;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

/**
 * Ce que le lien de suivi montre : l'avancement de la commande, sans aucune donnée personnelle. Ni nom, ni téléphone,
 * ni adresse, ni repère du client (le point de retrait est une adresse de la boutique) ; ni identifiants internes, ni moyen de paiement, ni motif d'annulation.
 *
 * @param itemCount nombre d'articles (somme des quantités)
 * @param shopSlug adresse de la boutique : la vitrine vérifie que le lien est ouvert sur le domaine de la boutique
 * @param smsStopToken jeton du lien « STOP », présent seulement si le client reçoit les offres par SMS
 */
public record TrackingView(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String number,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OrderStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<TrackingStep> history,
        String shopName,
        String shopSlug,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int itemCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<TrackingItem> items,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long totalAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String currency,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) DeliveryQuote.Method deliveryMethod,
        @JsonInclude(JsonInclude.Include.NON_NULL) String pickupName,
        @JsonInclude(JsonInclude.Include.NON_NULL) String pickupAddress,
        @JsonInclude(JsonInclude.Include.NON_NULL) String smsStopToken) {

    /** Un changement de statut et sa date. */
    public record TrackingStep(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            OrderStatus status,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant at) {}

    public record TrackingItem(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String name,

            String variantLabel,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int quantity) {}

    static TrackingView of(Order order, String shopName, String shopSlug) {
        DeliveryAddress address = order.getDelivery();
        return new TrackingView(
                order.getNumber(),
                order.getStatus(),
                order.getHistory().stream()
                        .map(change -> new TrackingStep(change.getToStatus(), change.getChangedAt()))
                        .toList(),
                shopName,
                shopSlug,
                order.getLines().stream().mapToInt(OrderLine::getQuantity).sum(),
                order.getLines().stream()
                        .map(line ->
                                new TrackingItem(line.getProductName(), line.getVariantLabel(), line.getQuantity()))
                        .toList(),
                order.getTotalAmount(),
                order.getCurrency(),
                address == null ? DeliveryQuote.Method.PICKUP : address.getMethod(),
                address == null ? null : address.getPickupName(),
                address == null ? null : address.getPickupAddress(),
                null);
    }

    TrackingView withSmsStopToken(String token) {
        return new TrackingView(
                number,
                status,
                history,
                shopName,
                shopSlug,
                itemCount,
                items,
                totalAmount,
                currency,
                deliveryMethod,
                pickupName,
                pickupAddress,
                token);
    }
}
