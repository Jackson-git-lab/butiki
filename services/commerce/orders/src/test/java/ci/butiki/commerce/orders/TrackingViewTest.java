package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class TrackingViewTest {

    @Test
    void showsTheProgressOfTheOrder() {
        Order order = OrderTrackingTest.order();
        order.changeStatus(OrderStatus.PREPARING, Actor.MERCHANT, null, Instant.parse("2026-12-10T11:00:00Z"));

        TrackingView view = TrackingView.of(order, "Chez Awa", "chez-awa");

        assertThat(view.number()).isEqualTo("1001");
        assertThat(view.status()).isEqualTo(OrderStatus.PREPARING);
        assertThat(view.history())
                .extracting(TrackingView.TrackingStep::status, TrackingView.TrackingStep::at)
                .containsExactly(
                        org.assertj.core.api.Assertions.tuple(
                                OrderStatus.PENDING_PAYMENT, Instant.parse("2026-12-10T10:00:00Z")),
                        org.assertj.core.api.Assertions.tuple(
                                OrderStatus.PREPARING, Instant.parse("2026-12-10T11:00:00Z")));
        assertThat(view.itemCount()).isEqualTo(3);
        assertThat(view.items()).extracting(TrackingView.TrackingItem::name).containsExactly("Pagne wax", "Foulard");
        assertThat(view.totalAmount()).isEqualTo(14_500);
        assertThat(view.currency()).isEqualTo("XOF");
        assertThat(view.deliveryMethod()).isEqualTo(DeliveryQuote.Method.HOME);
    }

    @Test
    void anOrderWithoutAddressIsAPickup() {
        Order order = new Order(
                UUID.randomUUID(),
                "1002",
                PaymentMethod.WAVE,
                new Customer(null, "+2250700000001", "Awa"),
                List.of(new OrderLine(UUID.randomUUID(), null, "Pagne", null, 1, 5_000)),
                0,
                java.util.Currency.getInstance("XOF"),
                Instant.parse("2026-12-10T10:00:00Z"));

        assertThat(TrackingView.of(order, null, null).deliveryMethod()).isEqualTo(DeliveryQuote.Method.PICKUP);
    }

    @Test
    void neverExposesPersonalDataNorInternalIdentifiers() throws Exception {
        TrackingView view = TrackingView.of(OrderTrackingTest.order(), "Chez Awa", "chez-awa");

        String json = JsonMapper.builder().build().writeValueAsString(view);

        assertThat(json)
                .doesNotContain("Awa Koné")
                .doesNotContain("+2250712345678")
                .doesNotContain("0712345678")
                .doesNotContain("Cocody")
                .doesNotContain("Riviera")
                .doesNotContain("pharmacie")
                .doesNotContainIgnoringCase("phone")
                .doesNotContainIgnoringCase("customer")
                .doesNotContainIgnoringCase("landmark")
                .doesNotContainIgnoringCase("address");
        assertThat(JsonMapper.builder().build().readTree(json).propertyNames())
                .containsExactlyInAnyOrder(
                        "number",
                        "status",
                        "history",
                        "shopName",
                        "shopSlug",
                        "itemCount",
                        "items",
                        "totalAmount",
                        "currency",
                        "deliveryMethod");
    }
}
