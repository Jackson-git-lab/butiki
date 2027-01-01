package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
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
        List<PaymentMethod> paymentMethods,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "Frais des moyens de paiement en ligne ; le paiement à la livraison n'en a pas")
        List<OnlineMethod> onlinePayments,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "Points de retrait proposés ; vide : le retrait se fait à la boutique")
        List<PickupPointResponse> pickupPoints) {

    /**
     * Les frais d'un panier sont donnés par sa validation : ces taux ne servent qu'à les annoncer.
     *
     * @param collectionRateBps taux d'encaissement, en points de base (1 % = 100)
     * @param payoutRateBps taux du reversement, en points de base
     * @param minAmount plus petit montant payable, frais compris
     * @param maxAmount plus grand montant payable, frais compris
     */
    public record OnlineMethod(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            PaymentMethod method,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int collectionRateBps,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int payoutRateBps,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long minAmount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long maxAmount) {}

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

    /** @param terms conditions du paiement en ligne de la boutique ; null s'il n'est pas proposé */
    static DeliveryResponse of(
            DeliverySettings settings,
            List<DeliveryZone> zones,
            OnlinePaymentProperties.Terms terms,
            List<PickupPoint> pickupPoints) {
        List<OnlineMethod> online = terms == null
                ? List.of()
                : terms.methods().stream()
                        .map(method -> new OnlineMethod(
                                method,
                                terms.collectionRateBps(),
                                terms.payoutRateBps(),
                                terms.minAmount(),
                                terms.maxAmount()))
                        .toList();
        List<PaymentMethod> methods = new ArrayList<>();
        if (settings.isCashOnDeliveryEnabled()) {
            methods.add(PaymentMethod.CASH_ON_DELIVERY);
        }
        online.forEach(offer -> methods.add(offer.method()));
        return new DeliveryResponse(
                settings.isPickupEnabled(),
                settings.isCashOnDeliveryEnabled(),
                settings.getFreeShippingFromAmount(),
                zones.stream().map(Zone::of).toList(),
                methods,
                online,
                pickupPoints.stream().map(PickupPointResponse::of).toList());
    }
}
