package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.orders.DeliveryRejectedException.Reason;
import ci.butiki.commerce.tenancy.ShopContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DeliveryTest {

    private final DeliverySettingsRepository settings = mock(DeliverySettingsRepository.class);
    private final DeliveryZoneRepository zoneRepository = mock(DeliveryZoneRepository.class);
    private final OnlinePayments onlinePayments = mock(OnlinePayments.class);
    private final PickupPoints pickupPoints = mock(PickupPoints.class);
    private final Delivery delivery = new Delivery(settings, zoneRepository, onlinePayments, pickupPoints);
    private final UUID shopId = UUID.randomUUID();
    private final List<DeliveryZone> zones = new ArrayList<>();

    @BeforeEach
    void setUp() {
        when(zoneRepository.findAllByOrderByCreatedAtAsc()).thenReturn(zones);
        when(zoneRepository.save(any())).thenAnswer(call -> {
            zones.add(call.getArgument(0));
            return call.getArgument(0);
        });
        when(settings.findById(shopId)).thenReturn(Optional.empty());
    }

    @Test
    void withoutSettingsPickupIsOfferedAndCashOnDeliveryIsNot() {
        DeliveryResponse response = inShop(delivery::get);

        assertThat(response.pickup()).isTrue();
        assertThat(response.cashOnDelivery()).isFalse();
        assertThat(response.freeShippingFromAmount()).isNull();
        assertThat(response.zones()).isEmpty();
    }

    @Test
    void theOnlineMethodsOfTheShopComeWithTheirRates() {
        when(onlinePayments.terms(shopId))
                .thenReturn(Optional.of(new OnlinePaymentProperties.Terms(
                        List.of(PaymentMethod.WAVE), "XOF", 250, 150, 100, 2_000_000)));

        DeliveryResponse response = inShop(delivery::get);

        assertThat(response.paymentMethods()).containsExactly(PaymentMethod.WAVE);
        assertThat(response.onlinePayments())
                .containsExactly(new DeliveryResponse.OnlineMethod(PaymentMethod.WAVE, 250, 150, 100, 2_000_000));
    }

    @Test
    void savesOptions() {
        inShop(() -> delivery.saveOptions(new DeliveryOptionsRequest(false, true, 30_000L)));

        verify(settings).save(any(DeliverySettings.class));
        assertThatThrownBy(() -> inShop(() -> delivery.saveOptions(new DeliveryOptionsRequest(true, true, 0L))))
                .isInstanceOfSatisfying(DeliveryRejectedException.class, e -> {
                    assertThat(e.reason()).isEqualTo(Reason.INVALID);
                    assertThat(e.details()).containsExactly("freeShippingFromAmount");
                });
    }

    @Test
    void createsAZoneWithCleanedNames() {
        DeliveryResponse.Zone zone = inShop(() -> delivery.createZone(
                new ZoneRequest(" Abidjan sud ", List.of("Koumassi", " Port-Bouët "), 1_500L, "24 h")));

        assertThat(zone.name()).isEqualTo("Abidjan sud");
        assertThat(zone.areas()).containsExactly("Koumassi", "Port-Bouët");
        assertThat(zone.feeAmount()).isEqualTo(1_500);
    }

    @Test
    void rejectsInvalidFields() {
        assertThatThrownBy(() -> inShop(() -> delivery.createZone(new ZoneRequest(" ", List.of(), -1L, ""))))
                .isInstanceOfSatisfying(
                        DeliveryRejectedException.class,
                        e -> assertThat(e.details()).containsExactly("name", "areas", "feeAmount", "delay"));
        // Deux fois la même commune dans la zone, écrite autrement.
        assertThatThrownBy(() -> inShop(() ->
                        delivery.createZone(new ZoneRequest("Sud", List.of("Port-Bouët", "port bouet"), 0L, "24 h"))))
                .isInstanceOfSatisfying(
                        DeliveryRejectedException.class,
                        e -> assertThat(e.details()).containsExactly("areas"));
    }

    @Test
    void anAreaBelongsToOneZoneOnly() {
        DeliveryResponse.Zone south = inShop(
                () -> delivery.createZone(new ZoneRequest("Sud", List.of("Koumassi", "Port-Bouët"), 1_500L, "24 h")));

        assertThatThrownBy(() -> inShop(() -> delivery.createZone(
                        new ZoneRequest("Est", List.of("PORT BOUET", "Bingerville"), 2_000L, "48 h"))))
                .isInstanceOfSatisfying(DeliveryRejectedException.class, e -> {
                    assertThat(e.reason()).isEqualTo(Reason.AREA_TAKEN);
                    assertThat(e.details()).containsExactly("PORT BOUET");
                });

        // La zone elle-même peut garder ses communes en changeant d'autres champs.
        when(zoneRepository.findById(new ZoneKey(shopId, south.id()))).thenReturn(Optional.of(zones.getFirst()));
        DeliveryResponse.Zone updated = inShop(() -> delivery.updateZone(
                south.id(), new ZoneRequest("Sud", List.of("Port-Bouët", "Koumassi"), 1_000L, "24 h")));
        assertThat(updated.areas()).containsExactly("Port-Bouët", "Koumassi");
        assertThat(updated.feeAmount()).isEqualTo(1_000);
    }

    @Test
    void quotesTheFeeOfTheAreaZoneUnlessShippingIsFree() {
        inShop(() -> delivery.createZone(new ZoneRequest("Sud", List.of("Koumassi", "Port-Bouët"), 1_500L, "24 h")));
        DeliverySettings options = DeliverySettings.defaults(shopId);
        options.apply(new DeliveryOptionsRequest(true, false, 30_000L));
        when(settings.findById(shopId)).thenReturn(Optional.of(options));

        DeliveryQuote paid = inShop(() -> delivery.quote(10_000, "port bouet"));
        assertThat(paid.method()).isEqualTo(DeliveryQuote.Method.HOME);
        assertThat(paid.area()).isEqualTo("Port-Bouët");
        assertThat(paid.zoneName()).isEqualTo("Sud");
        assertThat(paid.feeAmount()).isEqualTo(1_500);
        assertThat(paid.free()).isFalse();
        assertThat(paid.delay()).isEqualTo("24 h");

        DeliveryQuote free = inShop(() -> delivery.quote(30_000, "Koumassi"));
        assertThat(free.feeAmount()).isZero();
        assertThat(free.free()).isTrue();

        assertThat(inShop(() -> delivery.quote(5_000, null)).method()).isEqualTo(DeliveryQuote.Method.PICKUP);
        assertThatThrownBy(() -> inShop(() -> delivery.quote(5_000, "Yopougon")))
                .isInstanceOfSatisfying(
                        DeliveryRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.UNKNOWN_AREA));
    }

    @Test
    void pickupCanBeTurnedOff() {
        DeliverySettings options = DeliverySettings.defaults(shopId);
        options.apply(new DeliveryOptionsRequest(false, true, null));
        when(settings.findById(shopId)).thenReturn(Optional.of(options));

        assertThatThrownBy(() -> inShop(() -> delivery.quote(5_000, null)))
                .isInstanceOfSatisfying(
                        DeliveryRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.PICKUP_UNAVAILABLE));
    }

    @Test
    void pickupPointsAreOnlyShownWithPickupOn() {
        PickupPoint point =
                new PickupPoint(shopId, 1, new PickupPointRequest("Marché", "Adjamé", "Allée 3", null, null, null));
        when(pickupPoints.offered()).thenReturn(List.of(point));

        assertThat(inShop(delivery::get).pickupPoints()).containsExactly(PickupPointResponse.of(point));

        DeliverySettings options = DeliverySettings.defaults(shopId);
        options.apply(new DeliveryOptionsRequest(false, true, null));
        when(settings.findById(shopId)).thenReturn(Optional.of(options));

        assertThat(inShop(delivery::get).pickupPoints()).isEmpty();
    }

    @Test
    void unknownZoneAndZoneLimit() {
        when(zoneRepository.findById(any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> inShop(() -> {
                    delivery.deleteZone(UUID.randomUUID());
                    return null;
                }))
                .isInstanceOfSatisfying(
                        DeliveryRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.ZONE_NOT_FOUND));

        for (int i = 0; i < Delivery.MAX_ZONES; i++) {
            int n = i;
            inShop(() -> delivery.createZone(new ZoneRequest("Zone " + n, List.of("Commune " + n), 1_000L, "24 h")));
        }
        assertThatThrownBy(() -> inShop(
                        () -> delivery.createZone(new ZoneRequest("Une de trop", List.of("Ailleurs"), 1_000L, "24 h"))))
                .isInstanceOfSatisfying(
                        DeliveryRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.TOO_MANY_ZONES));
    }

    @Test
    void areaKeysIgnoreCaseAccentsAndPunctuation() {
        assertThat(DeliveryArea.key(" Port-Bouët ")).isEqualTo("port bouet");
        assertThat(DeliveryArea.key("Cocody  Angré")).isEqualTo("cocody angre");
        assertThat(DeliveryArea.key("Marcory’Zone 4")).isEqualTo("marcory zone 4");
    }

    private <T> T inShop(Supplier<T> work) {
        return ShopContext.run(shopId, work);
    }
}
