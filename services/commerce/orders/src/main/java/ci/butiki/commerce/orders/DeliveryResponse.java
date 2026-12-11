package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

/** Réglages de livraison d'une boutique, pour le back-office comme pour la vitrine. */
public record DeliveryResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean pickup,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean cashOnDelivery,
        Long freeShippingFromAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Zone> zones,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "Moyens de paiement que la boutique accepte à la commande")
        List<PaymentMethod> paymentMethods) {

    public record Zone(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String name,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<String> areas,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long feeAmount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String delay) {

        static Zone of(DeliveryZone zone) {
            return new Zone(
                    zone.getId(),
                    zone.getName(),
                    zone.getAreas().stream().map(DeliveryArea::getName).toList(),
                    zone.getFeeAmount(),
                    zone.getDelay());
        }
    }

    static DeliveryResponse of(DeliverySettings settings, List<DeliveryZone> zones) {
        return new DeliveryResponse(
                settings.isPickupEnabled(),
                settings.isCashOnDeliveryEnabled(),
                settings.getFreeShippingFromAmount(),
                zones.stream().map(Zone::of).toList(),
                settings.isCashOnDeliveryEnabled() ? List.of(PaymentMethod.CASH_ON_DELIVERY) : List.of());
    }
}
