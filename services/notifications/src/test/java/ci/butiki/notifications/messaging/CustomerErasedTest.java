package ci.butiki.notifications.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;

/** Effacement d'un client : messages en attente annulés, numéro retiré, rien d'autre touché. */
class CustomerErasedTest extends RabbitTestSupport {

    private static final String PHONE = "+2250712345678";
    private static final String TYPE = "commerce.customer.erased";

    private final UUID shopId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();

    private void createOrder(UUID shop, UUID order) {
        publish(shopOrderCreated(UUID.randomUUID(), shop, order, "CI", "XOF", "HOME"));
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(phone(shop, order)).containsExactly(PHONE));
    }

    private String erased(UUID eventId, UUID order) {
        return envelope(eventId, TYPE, 1, shopId).formatted("""
                        {"shopCustomerId":"%s","orderIds":["%s"]}""".formatted(UUID.randomUUID(), order));
    }

    private void send(String body) {
        rabbit.send("butiki.commerce", TYPE, new Message(body.getBytes(StandardCharsets.UTF_8)));
    }

    private double outcome(String queue, String outcome) {
        return meters.counter("butiki.notifications.events", "queue", queue, "outcome", outcome)
                .count();
    }

    private void awaitOutcome(String queue, String outcome, double before) {
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(outcome(queue, outcome)).isEqualTo(before + 1));
    }

    private List<String> phone(UUID shop, UUID order) {
        return jdbc.queryForList(
                "select phone from notifications.order_contacts where shop_id = ? and order_id = ?",
                String.class,
                shop,
                order);
    }

    /** « statut destinataire » des messages au client. */
    private List<String> customerMessages(UUID shop) {
        return jdbc.queryForList(
                "select status || ' ' || coalesce(recipient, '-') from notifications.outgoing_messages"
                        + " where shop_id = ? and recipient_role = 'CUSTOMER'",
                String.class,
                shop);
    }

    @Test
    void pendingMessagesAreCancelledAndTheNumberIsRemovedInThatShopOnly() {
        UUID otherShop = UUID.randomUUID();
        UUID otherOrder = UUID.randomUUID();
        createOrder(shopId, orderId);
        createOrder(otherShop, otherOrder);
        double processed = outcome(ERASED_QUEUE, "processed");

        send(erased(UUID.randomUUID(), orderId));
        awaitOutcome(ERASED_QUEUE, "processed", processed);

        assertThat(phone(shopId, orderId)).containsExactly("+99900000000");
        assertThat(customerMessages(shopId)).containsExactly("SKIPPED -");
        assertThat(phone(otherShop, otherOrder)).containsExactly(PHONE);
        assertThat(customerMessages(otherShop)).containsExactly("PENDING " + PHONE);
    }

    @Test
    void theSameEventTwiceChangesNothing() {
        createOrder(shopId, orderId);
        String body = erased(UUID.randomUUID(), orderId);
        double duplicates = outcome(ERASED_QUEUE, "duplicate");

        send(body);
        send(body);
        awaitOutcome(ERASED_QUEUE, "duplicate", duplicates);

        assertThat(phone(shopId, orderId)).containsExactly("+99900000000");
        assertThat(customerMessages(shopId)).containsExactly("SKIPPED -");
    }

    @Test
    void aLateOrderEventDoesNotBringTheContactBack() {
        double processed = outcome(ERASED_QUEUE, "processed");
        send(erased(UUID.randomUUID(), orderId));
        awaitOutcome(ERASED_QUEUE, "processed", processed);
        double created = count("processed");

        publish(shopOrderCreated(UUID.randomUUID(), shopId, orderId, "CI", "XOF", "HOME"));
        awaitOutcome(QUEUE, "processed", created);

        assertThat(phone(shopId, orderId)).containsExactly("+99900000000");
        assertThat(customerMessages(shopId)).isEmpty();
    }

    @Test
    void aRefundOfAnErasedCustomerIsAcknowledgedWithoutMessage() {
        createOrder(shopId, orderId);
        double erasedBefore = outcome(ERASED_QUEUE, "processed");
        send(erased(UUID.randomUUID(), orderId));
        awaitOutcome(ERASED_QUEUE, "processed", erasedBefore);
        double refunds = outcome(REFUND_QUEUE, "processed");

        String refund = envelope(UUID.randomUUID(), "payments.refund.completed", 1, shopId)
                .formatted("""
                        {"refundId":"%s","paymentId":"%s","orderId":"%s","orderNumber":"1049",\
                        "amount":17000,"currency":"XOF"}""".formatted(UUID.randomUUID(), UUID.randomUUID(), orderId));
        rabbit.send(
                "butiki.payments", "payments.refund.completed", new Message(refund.getBytes(StandardCharsets.UTF_8)));
        awaitOutcome(REFUND_QUEUE, "processed", refunds);

        assertThat(customerMessages(shopId)).containsExactly("SKIPPED -");
    }
}
