package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import ci.butiki.commerce.orders.Actor;
import ci.butiki.commerce.orders.CancellationReason;
import ci.butiki.commerce.orders.Customer;
import ci.butiki.commerce.orders.IllegalTransitionException;
import ci.butiki.commerce.orders.NewOrder;
import ci.butiki.commerce.orders.Order;
import ci.butiki.commerce.orders.OrderLine;
import ci.butiki.commerce.orders.OrderStatus;
import ci.butiki.commerce.orders.Orders;
import ci.butiki.commerce.orders.PaymentMethod;
import ci.butiki.commerce.orders.StatusChange;
import ci.butiki.commerce.tenancy.ShopContext;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Commandes avec PostgreSQL et RabbitMQ réels : statuts, historique, outbox et relais. */
@SpringBootTest(properties = "butiki.outbox.poll-interval=200ms")
@Import(TestcontainersConfiguration.class)
class OrdersTest {

    @Autowired
    Orders orders;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    RabbitTemplate rabbit;

    @Autowired
    RabbitAdmin admin;

    @Autowired
    TopicExchange commerceExchange;

    @Autowired
    PlatformTransactionManager transactionManager;

    private TransactionTemplate transactions;

    private final JsonMapper json = JsonMapper.builder().build();
    private final UUID shopId = UUID.randomUUID();
    private Queue queue;

    @BeforeEach
    void bindTestQueue() {
        transactions = new TransactionTemplate(transactionManager);
        // File ordinaire : une file exclusive appartient à une seule connexion, la lecture pourrait en utiliser une
        // autre.
        queue = new Queue("test.orders." + UUID.randomUUID(), false, false, false);
        admin.declareQueue(queue);
        Binding binding = BindingBuilder.bind(queue).to(commerceExchange).with("commerce.order.*");
        admin.declareBinding(binding);
    }

    @AfterEach
    void deleteTestQueue() {
        admin.deleteQueue(queue.getName());
    }

    @Test
    void paidOrderIsRecordedAndItsEventsArePublished() {
        Order order = ShopContext.run(shopId, () -> orders.place(newOrder(PaymentMethod.WAVE)));
        ShopContext.run(shopId, () -> orders.changeStatus(order.getId(), OrderStatus.PAID, Actor.SYSTEM));

        List<JsonNode> messages = receive(2);
        assertThat(messages)
                .extracting(m -> m.get("type").asString())
                .containsExactly("commerce.order.created", "commerce.order.paid");
        JsonNode created = messages.getFirst();
        assertThat(created.get("shopId").asString()).isEqualTo(shopId.toString());
        assertThat(created.get("version").asInt()).isEqualTo(1);
        assertThat(created.get("correlationId").asString()).isNotBlank();
        assertThat(created.get("occurredAt").asString()).endsWith("Z");
        JsonNode data = created.get("data");
        assertThat(data.get("orderId").asString()).isEqualTo(order.getId().toString());
        assertThat(data.get("totalAmount").asLong()).isEqualTo(11_500);
        assertThat(data.get("customer").get("phone").asString()).isEqualTo("+2250700000001");
        assertThat(data.get("lines")).hasSize(1);

        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(jdbc.queryForObject(
                                "select count(*) from orders.outbox_events where shop_id = ? and published_at is null",
                                Long.class,
                                shopId))
                        .isZero());

        // Historique lu dans une transaction de la boutique : hors boutique, la Row-Level Security le cache.
        List<OrderStatus> history = ShopContext.run(
                shopId,
                () -> transactions.execute(status -> orders.get(order.getId()).getHistory().stream()
                        .map(StatusChange::getToStatus)
                        .toList()));
        assertThat(history).containsExactly(OrderStatus.PENDING_PAYMENT, OrderStatus.PAID);
    }

    @Test
    void forbiddenTransitionLeavesNoEvent() {
        Order order = ShopContext.run(shopId, () -> orders.place(newOrder(PaymentMethod.WAVE)));

        assertThatThrownBy(() -> ShopContext.run(
                        shopId, () -> orders.changeStatus(order.getId(), OrderStatus.SHIPPED, Actor.MERCHANT)))
                .isInstanceOf(IllegalTransitionException.class);

        Long events =
                jdbc.queryForObject("select count(*) from orders.outbox_events where shop_id = ?", Long.class, shopId);
        assertThat(events).isEqualTo(1);
    }

    @Test
    void cancellationPublishesItsReason() {
        Order order = ShopContext.run(shopId, () -> orders.place(newOrder(PaymentMethod.CASH_ON_DELIVERY)));
        ShopContext.run(
                shopId, () -> orders.cancel(order.getId(), CancellationReason.STOCK_INSUFFICIENT, Actor.SYSTEM));

        List<JsonNode> messages = receive(2);
        JsonNode cancelled = messages.get(1);
        assertThat(cancelled.get("type").asString()).isEqualTo("commerce.order.cancelled");
        assertThat(cancelled.get("data").get("reason").asString()).isEqualTo("STOCK_INSUFFICIENT");
    }

    @Test
    void ordersOfAnotherShopAreInvisible() {
        Order order = ShopContext.run(shopId, () -> orders.place(newOrder(PaymentMethod.WAVE)));

        assertThatThrownBy(() -> ShopContext.run(UUID.randomUUID(), () -> orders.get(order.getId())))
                .isInstanceOf(java.util.NoSuchElementException.class);
    }

    private List<JsonNode> receive(int count) {
        List<JsonNode> received = new ArrayList<>();
        await().atMost(Duration.ofSeconds(10)).until(() -> {
            Message message = rabbit.receive(queue.getName(), 200);
            if (message != null) {
                assertThat(message.getMessageProperties().getContentType()).isEqualTo("application/json");
                JsonNode event = json.readTree(new String(message.getBody(), StandardCharsets.UTF_8));
                // La file reçoit aussi les événements encore en route des autres tests.
                if (event.get("shopId").asString().equals(shopId.toString())) {
                    received.add(event);
                }
            }
            return received.size() >= count;
        });
        return received;
    }

    private static NewOrder newOrder(PaymentMethod method) {
        String number = String.valueOf(System.nanoTime());
        return new NewOrder(
                number,
                method,
                new Customer(null, "+2250700000001", "Awa"),
                List.of(new OrderLine(UUID.randomUUID(), null, "Pagne wax", null, 2, 5_000)),
                1_500,
                Currency.getInstance("XOF"));
    }
}
