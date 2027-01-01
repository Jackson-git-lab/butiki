package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.orders.DeliveryRejectedException.Reason;
import ci.butiki.commerce.tenancy.PlanLimits;
import ci.butiki.commerce.tenancy.ShopContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class PickupPointsTest {

    private final UUID shopId = UUID.randomUUID();
    private final PickupPointRepository repository = mock(PickupPointRepository.class);
    private final PlanLimits plans = mock(PlanLimits.class);
    private final PickupPoints pickupPoints = new PickupPoints(repository, plans);
    private final List<PickupPoint> stored = new ArrayList<>();

    @BeforeEach
    void shopWithThePlan() {
        when(plans.includes(shopId, PlanLimits.PICKUP)).thenReturn(true);
        when(repository.findAllByOrderByPositionAscCreatedAtAsc()).thenReturn(stored);
        when(repository.save(any())).thenAnswer(call -> {
            stored.add(call.getArgument(0));
            return call.getArgument(0);
        });
        when(repository.findById(any()))
                .thenAnswer(call -> stored.stream()
                        .filter(point -> new PickupPointKey(shopId, point.getId()).equals(call.getArgument(0)))
                        .findFirst());
    }

    @Test
    void createsUpdatesAndDeletesAPoint() {
        PickupPointResponse created = inShop(() -> pickupPoints.create(
                new PickupPointRequest(" Marché ", " ", "Allée 3", "Lun-Sam", "+225 07 12 34 56 78", null)));

        assertThat(created.name()).isEqualTo("Marché");
        assertThat(created.area()).isNull();
        assertThat(created.active()).isTrue();

        PickupPointResponse updated = inShop(() -> pickupPoints.update(
                created.id(), new PickupPointRequest("Gare", "Plateau", "Rue 1", null, null, false)));

        assertThat(updated.name()).isEqualTo("Gare");
        assertThat(updated.active()).isFalse();
        assertThat(inShop(pickupPoints::list)).containsExactly(updated);
        assertThat(inShop(pickupPoints::offered)).isEmpty();

        inShop(() -> {
            pickupPoints.delete(created.id());
            return null;
        });
        verify(repository).delete(stored.getFirst());
    }

    @Test
    void rejectsInvalidFields() {
        var request =
                new PickupPointRequest(" ", "a".repeat(61), "a".repeat(201), "a".repeat(121), "appelez-moi", null);

        assertThatThrownBy(() -> inShop(() -> pickupPoints.create(request)))
                .isInstanceOfSatisfying(
                        DeliveryRejectedException.class,
                        e -> assertThat(e.details()).containsExactly("name", "area", "address", "hours", "phone"));
        verify(repository, never()).save(any());
    }

    @Test
    void tenPointsAtMost() {
        for (int i = 0; i < PickupPoints.MAX_POINTS; i++) {
            add("Point " + i);
        }

        rejected(() -> add("Un de trop"), Reason.TOO_MANY_PICKUP_POINTS);
        assertThat(stored).extracting(PickupPoint::getPosition).startsWith(1, 2, 3);
    }

    @Test
    void anUnknownPointIsNotFound() {
        rejected(
                () -> inShop(() -> pickupPoints.update(
                        UUID.randomUUID(), new PickupPointRequest("Gare", null, "Rue 1", null, null, null))),
                Reason.PICKUP_POINT_NOT_FOUND);
    }

    @Test
    void theOnlyPointIsChosenAndSeveralNeedAChoice() {
        assertThat(inShop(() -> pickupPoints.choose(null))).isEmpty();

        PickupPointResponse first = add("Marché");
        assertThat(inShop(() -> pickupPoints.choose(null)))
                .map(PickupPoint::getId)
                .contains(first.id());

        PickupPointResponse second = add("Gare");
        rejected(() -> inShop(() -> pickupPoints.choose(null)), Reason.PICKUP_POINT_REQUIRED);
        assertThat(inShop(() -> pickupPoints.choose(second.id())))
                .map(PickupPoint::getName)
                .contains("Gare");
        rejected(() -> inShop(() -> pickupPoints.choose(UUID.randomUUID())), Reason.PICKUP_POINT_UNAVAILABLE);
    }

    @Test
    void withoutThePlanPointsAreKeptButHidden() {
        PickupPointResponse point = add("Marché");
        when(plans.includes(shopId, PlanLimits.PICKUP)).thenReturn(false);

        assertThat(inShop(pickupPoints::offered)).isEmpty();
        assertThat(inShop(() -> pickupPoints.choose(null))).isEqualTo(Optional.empty());
        rejected(() -> inShop(() -> pickupPoints.choose(point.id())), Reason.PICKUP_POINT_UNAVAILABLE);
        rejected(() -> inShop(pickupPoints::list), Reason.NOT_IN_PLAN);
        rejected(() -> add("Gare"), Reason.NOT_IN_PLAN);
        assertThat(stored).hasSize(1);
    }

    @Test
    void closingTheShopErasesThePointsAndTheirCopies() {
        inShop(() -> {
            pickupPoints.forgetAll();
            return null;
        });

        verify(repository).deleteShop(shopId);
        verify(repository).eraseFromOrders(shopId);
    }

    @Test
    void theRoutesAnswerWithTheirStatuses() {
        var controller = new PickupPointController(pickupPoints);
        var request = new PickupPointRequest("Marché", null, "Allée 3", null, null, true);

        var created = inShop(() -> controller.createPickupPoint(shopId, request));
        UUID id = created.getBody().id();

        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(inShop(() -> controller.listPickupPoints(shopId))).hasSize(1);
        assertThat(inShop(() -> controller.updatePickupPoint(shopId, id, request))
                        .name())
                .isEqualTo("Marché");
        assertThat(inShop(() -> controller.deletePickupPoint(shopId, id)).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void everyRefusalHasAStableCode() {
        var errors = new DeliveryErrors();

        for (Reason reason : Reason.values()) {
            var response = errors.rejected(new DeliveryRejectedException(reason));

            assertThat(response.getBody().getProperties()).containsKey("code");
        }
        assertThat(errors.rejected(new DeliveryRejectedException(Reason.NOT_IN_PLAN))
                        .getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    private PickupPointResponse add(String name) {
        return inShop(() -> pickupPoints.create(new PickupPointRequest(name, null, "Rue 1", null, null, null)));
    }

    private void rejected(ThrowingCallable call, Reason reason) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        DeliveryRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(reason));
    }

    private <T> T inShop(Supplier<T> work) {
        return ShopContext.run(shopId, work);
    }
}
