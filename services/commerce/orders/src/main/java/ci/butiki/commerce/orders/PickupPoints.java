package ci.butiki.commerce.orders;

import ci.butiki.commerce.orders.DeliveryRejectedException.Reason;
import ci.butiki.commerce.tenancy.PlanLimits;
import ci.butiki.commerce.tenancy.ShopContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Points de retrait de la boutique courante (offre Business). Sans cette fonction, ou sans point actif, le retrait se
 * fait à la boutique comme avant : les points restent enregistrés, mais ne sont plus proposés.
 */
@Service
class PickupPoints {

    static final int MAX_POINTS = 10;

    private static final Pattern PHONE = Pattern.compile("[0-9+ .()\\-]{6,20}");

    private final PickupPointRepository points;
    private final PlanLimits plans;

    PickupPoints(PickupPointRepository points, PlanLimits plans) {
        this.points = points;
        this.plans = plans;
    }

    @Transactional(readOnly = true)
    public List<PickupPointResponse> list() {
        requirePlan();
        return points.findAllByOrderByPositionAscCreatedAtAsc().stream()
                .map(PickupPointResponse::of)
                .toList();
    }

    @Transactional
    public PickupPointResponse create(PickupPointRequest request) {
        requirePlan();
        List<PickupPoint> existing = points.findAllByOrderByPositionAscCreatedAtAsc();
        if (existing.size() >= MAX_POINTS) {
            throw new DeliveryRejectedException(Reason.TOO_MANY_PICKUP_POINTS);
        }
        check(request);
        int position =
                existing.stream().mapToInt(PickupPoint::getPosition).max().orElse(0) + 1;
        return PickupPointResponse.of(points.save(new PickupPoint(ShopContext.require(), position, request)));
    }

    @Transactional
    public PickupPointResponse update(UUID pointId, PickupPointRequest request) {
        requirePlan();
        PickupPoint point = find(pointId);
        check(request);
        point.apply(request);
        return PickupPointResponse.of(point);
    }

    /** Les commandes déjà passées gardent leur copie du point. */
    @Transactional
    public void delete(UUID pointId) {
        requirePlan();
        points.delete(find(pointId));
    }

    /** Les points proposés aux clients ; aucun si l'offre ne les inclut pas. */
    @Transactional(readOnly = true)
    public List<PickupPoint> offered() {
        if (!plans.includes(ShopContext.require(), PlanLimits.PICKUP)) {
            return List.of();
        }
        return points.findAllByOrderByPositionAscCreatedAtAsc().stream()
                .filter(PickupPoint::isActive)
                .toList();
    }

    /**
     * Le point où la commande sera retirée : celui demandé, ou le seul proposé. Vide quand le retrait se fait à la
     * boutique.
     *
     * @param requested point choisi par le client ; null sans choix
     * @throws DeliveryRejectedException plusieurs points et aucun choisi, ou point qui n'est plus proposé
     */
    @Transactional(readOnly = true)
    public Optional<PickupPoint> choose(UUID requested) {
        List<PickupPoint> offered = offered();
        if (requested != null) {
            // Jamais remplacé par un autre : le client irait au mauvais endroit.
            return Optional.of(offered.stream()
                    .filter(point -> point.getId().equals(requested))
                    .findFirst()
                    .orElseThrow(() -> new DeliveryRejectedException(Reason.PICKUP_POINT_UNAVAILABLE)));
        }
        if (offered.size() > 1) {
            throw new DeliveryRejectedException(Reason.PICKUP_POINT_REQUIRED);
        }
        return offered.stream().findFirst();
    }

    /** Effacement d'une boutique fermée : les points et leur copie sur les commandes. */
    @Transactional
    public void forgetAll() {
        UUID shopId = ShopContext.require();
        points.deleteShop(shopId);
        points.eraseFromOrders(shopId);
    }

    private PickupPoint find(UUID pointId) {
        return points.findById(new PickupPointKey(ShopContext.require(), pointId))
                .orElseThrow(() -> new DeliveryRejectedException(Reason.PICKUP_POINT_NOT_FOUND));
    }

    private void requirePlan() {
        if (!plans.includes(ShopContext.require(), PlanLimits.PICKUP)) {
            throw new DeliveryRejectedException(Reason.NOT_IN_PLAN);
        }
    }

    private static void check(PickupPointRequest request) {
        List<String> invalid = new ArrayList<>();
        String name = PickupPointRequest.clean(request.name());
        if (name == null || name.length() > 60) {
            invalid.add("name");
        }
        if (longerThan(request.area(), 60)) {
            invalid.add("area");
        }
        String address = PickupPointRequest.clean(request.address());
        if (address == null || address.length() > 200) {
            invalid.add("address");
        }
        if (longerThan(request.hours(), 120)) {
            invalid.add("hours");
        }
        String phone = PickupPointRequest.clean(request.phone());
        if (phone != null && !PHONE.matcher(phone).matches()) {
            invalid.add("phone");
        }
        if (!invalid.isEmpty()) {
            throw new DeliveryRejectedException(Reason.INVALID, invalid);
        }
    }

    private static boolean longerThan(String value, int max) {
        String cleaned = PickupPointRequest.clean(value);
        return cleaned != null && cleaned.length() > max;
    }
}
