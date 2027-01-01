package ci.butiki.commerce.orders;

import ci.butiki.commerce.orders.DeliveryRejectedException.Reason;
import ci.butiki.commerce.tenancy.ShopContext;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Réglages de livraison de la boutique courante : zones (communes couvertes, prix, délai), retrait à la boutique,
 * paiement à la livraison, livraison offerte. Calcule aussi les frais d'un panier : le navigateur ne les calcule
 * jamais lui-même.
 */
@Service
public class Delivery {

    static final int MAX_ZONES = 50;
    static final int MAX_AREAS_PER_ZONE = 100;
    static final long MAX_AMOUNT = 10_000_000;

    private final DeliverySettingsRepository settings;
    private final DeliveryZoneRepository zones;
    private final OnlinePayments onlinePayments;

    private final PickupPoints pickupPoints;

    Delivery(
            DeliverySettingsRepository settings,
            DeliveryZoneRepository zones,
            OnlinePayments onlinePayments,
            PickupPoints pickupPoints) {
        this.settings = settings;
        this.zones = zones;
        this.onlinePayments = onlinePayments;
        this.pickupPoints = pickupPoints;
    }

    @Transactional(readOnly = true)
    public DeliveryResponse get() {
        DeliverySettings options = currentSettings();
        return DeliveryResponse.of(
                options,
                zones.findAllByOrderByCreatedAtAsc(),
                onlinePayments.terms(ShopContext.require()).orElse(null),
                options.isPickupEnabled() ? pickupPoints.offered() : List.of());
    }

    /** Les options de la boutique, ou celles par défaut si elle n'en a jamais enregistré. */
    @Transactional(readOnly = true)
    public DeliverySettings currentSettings() {
        UUID shopId = ShopContext.require();
        return settings.findById(shopId).orElseGet(() -> DeliverySettings.defaults(shopId));
    }

    @Transactional
    public DeliveryResponse saveOptions(DeliveryOptionsRequest request) {
        Long freeFrom = request.freeShippingFromAmount();
        if (freeFrom != null && (freeFrom <= 0 || freeFrom > MAX_AMOUNT)) {
            throw new DeliveryRejectedException(Reason.INVALID, List.of("freeShippingFromAmount"));
        }
        DeliverySettings current = currentSettings();
        current.apply(request);
        settings.save(current);
        return get();
    }

    @Transactional
    public DeliveryResponse.Zone createZone(ZoneRequest request) {
        List<DeliveryZone> existing = zones.findAllByOrderByCreatedAtAsc();
        if (existing.size() >= MAX_ZONES) {
            throw new DeliveryRejectedException(Reason.TOO_MANY_ZONES);
        }
        check(request, existing, null);
        DeliveryZone zone = zones.save(new DeliveryZone(ShopContext.require(), request));
        return DeliveryResponse.Zone.of(zone);
    }

    @Transactional
    public DeliveryResponse.Zone updateZone(UUID zoneId, ZoneRequest request) {
        DeliveryZone zone = find(zoneId);
        check(request, zones.findAllByOrderByCreatedAtAsc(), zoneId);
        zone.apply(request);
        return DeliveryResponse.Zone.of(zone);
    }

    @Transactional
    public void deleteZone(UUID zoneId) {
        zones.delete(find(zoneId));
    }

    /**
     * Frais de livraison d'un panier.
     *
     * @param area commune de livraison ; null pour un retrait à la boutique
     */
    @Transactional(readOnly = true)
    public DeliveryQuote quote(long subtotalAmount, String area) {
        DeliverySettings options = currentSettings();
        if (area == null) {
            if (!options.isPickupEnabled()) {
                throw new DeliveryRejectedException(Reason.PICKUP_UNAVAILABLE);
            }
            return new DeliveryQuote(DeliveryQuote.Method.PICKUP, null, null, 0, false, null);
        }
        String key = DeliveryArea.key(area);
        DeliveryZone zone = zones.findAllByOrderByCreatedAtAsc().stream()
                .filter(candidate -> candidate.covers(key))
                .findFirst()
                .orElseThrow(() -> new DeliveryRejectedException(Reason.UNKNOWN_AREA));
        String name = zone.getAreas().stream()
                .filter(candidate -> candidate.getNameKey().equals(key))
                .findFirst()
                .orElseThrow()
                .getName();
        boolean free = options.isFreeFor(subtotalAmount) && zone.getFeeAmount() > 0;
        return new DeliveryQuote(
                DeliveryQuote.Method.HOME, name, zone.getName(), free ? 0 : zone.getFeeAmount(), free, zone.getDelay());
    }

    /** Le point d'une commande à retirer (voir {@link PickupPoints#choose}) ; vide pour un retrait à la boutique. */
    @Transactional(readOnly = true)
    public Optional<PickupPoint> pickupPoint(UUID requested) {
        return pickupPoints.choose(requested);
    }

    private DeliveryZone find(UUID zoneId) {
        return zones.findById(new ZoneKey(ShopContext.require(), zoneId))
                .orElseThrow(() -> new DeliveryRejectedException(Reason.ZONE_NOT_FOUND));
    }

    /** Champs obligatoires et limites, puis communes déjà couvertes par une autre zone. */
    private static void check(ZoneRequest request, List<DeliveryZone> existing, UUID zoneId) {
        List<String> invalid = new ArrayList<>();
        if (blank(request.name()) || request.name().strip().length() > 60) {
            invalid.add("name");
        }
        List<String> areas = request.areas() == null ? List.of() : request.areas();
        Set<String> keys = new HashSet<>();
        boolean areasValid = !areas.isEmpty() && areas.size() <= MAX_AREAS_PER_ZONE;
        for (String area : areas) {
            areasValid &= !blank(area) && area.strip().length() <= 60 && keys.add(DeliveryArea.key(area));
        }
        if (!areasValid) {
            invalid.add("areas");
        }
        if (request.feeAmount() == null || request.feeAmount() < 0 || request.feeAmount() > MAX_AMOUNT) {
            invalid.add("feeAmount");
        }
        if (blank(request.delay()) || request.delay().strip().length() > 30) {
            invalid.add("delay");
        }
        if (!invalid.isEmpty()) {
            throw new DeliveryRejectedException(Reason.INVALID, invalid);
        }
        List<String> taken = areas.stream()
                .filter(area -> existing.stream()
                        .filter(zone -> !zone.getId().equals(zoneId))
                        .anyMatch(zone -> zone.covers(DeliveryArea.key(area))))
                .map(String::strip)
                .toList();
        if (!taken.isEmpty()) {
            throw new DeliveryRejectedException(Reason.AREA_TAKEN, taken);
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
