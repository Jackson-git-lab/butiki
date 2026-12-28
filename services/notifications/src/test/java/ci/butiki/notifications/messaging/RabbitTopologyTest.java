package ci.butiki.notifications.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.notifications.TestcontainersConfiguration;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.web.client.RestClient;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import tools.jackson.databind.JsonNode;

/** Lit les files et les liaisons réelles par l'API de gestion de RabbitMQ. */
@SpringBootTest(
        properties = {"butiki.notifications.dispatcher.enabled=false", "butiki.notifications.consumers.enabled=false"})
@Import(TestcontainersConfiguration.class)
class RabbitTopologyTest {

    @Autowired
    RabbitMQContainer rabbit;

    private JsonNode get(String path) {
        return RestClient.builder()
                .defaultHeaders(h -> h.setBasicAuth(rabbit.getAdminUsername(), rabbit.getAdminPassword()))
                .build()
                .get()
                .uri(URI.create(rabbit.getHttpUrl() + path))
                .retrieve()
                .body(JsonNode.class);
    }

    @Test
    void consumerQueueIsQuorumWithDeadLetterAndDeliveryLimit() {
        JsonNode queue = get("/api/queues/%2F/notifications.order-created");

        assertThat(queue.get("type").asString()).isEqualTo("quorum");
        assertThat(queue.get("durable").asBoolean()).isTrue();
        assertThat(queue.get("arguments").get("x-dead-letter-exchange").asString())
                .isEqualTo("butiki.dlx");
        assertThat(queue.get("arguments").get("x-dead-letter-routing-key").asString())
                .isEqualTo("notifications.order-created");
        assertThat(queue.get("arguments").get("x-delivery-limit").asInt()).isEqualTo(5);
    }

    @Test
    void consumerQueueIsBoundToTheOrderCreatedKey() {
        assertThat(bindings("notifications.order-created")).containsExactly("butiki.commerce:commerce.order.created");
    }

    @Test
    void deadLetterQueueIsBoundToTheDeadLetterExchangeWithTheQueueName() {
        JsonNode queue = get("/api/queues/%2F/notifications.order-created.dlq");

        assertThat(queue.get("type").asString()).isEqualTo("quorum");
        assertThat(bindings("notifications.order-created.dlq"))
                .containsExactly("butiki.dlx:notifications.order-created");
    }

    @Test
    void statusQueueReceivesEveryStatusChangeAndHasItsDeadLetterQueue() {
        assertThat(get("/api/queues/%2F/notifications.order-status").get("type").asString())
                .isEqualTo("quorum");
        assertThat(bindings("notifications.order-status"))
                .containsExactlyInAnyOrder(
                        "butiki.commerce:commerce.order.paid",
                        "butiki.commerce:commerce.order.preparing",
                        "butiki.commerce:commerce.order.shipped",
                        "butiki.commerce:commerce.order.delivered",
                        "butiki.commerce:commerce.order.cancelled");
        assertThat(bindings("notifications.order-status.dlq")).containsExactly("butiki.dlx:notifications.order-status");
    }

    @Test
    void refundQueueReceivesBothRefundEventsAndHasItsDeadLetterQueue() {
        assertThat(get("/api/queues/%2F/notifications.refunds").get("type").asString())
                .isEqualTo("quorum");
        assertThat(bindings("notifications.refunds"))
                .containsExactlyInAnyOrder(
                        "butiki.payments:payments.refund.completed", "butiki.payments:payments.refund.blocked");
        assertThat(bindings("notifications.refunds.dlq")).containsExactly("butiki.dlx:notifications.refunds");
    }

    @Test
    void subscriptionQueueReceivesInvoicesAndHasItsDeadLetterQueue() {
        assertThat(get("/api/queues/%2F/notifications.subscriptions")
                        .get("type")
                        .asString())
                .isEqualTo("quorum");
        assertThat(bindings("notifications.subscriptions"))
                .containsExactly("butiki.commerce:commerce.subscription.invoice-issued");
        assertThat(bindings("notifications.subscriptions.dlq"))
                .containsExactly("butiki.dlx:notifications.subscriptions");
    }

    @Test
    void customerErasedQueueIsBoundAndHasItsDeadLetterQueue() {
        assertThat(get("/api/queues/%2F/notifications.customer-erased")
                        .get("type")
                        .asString())
                .isEqualTo("quorum");
        assertThat(bindings("notifications.customer-erased"))
                .containsExactly("butiki.commerce:commerce.customer.erased");
        assertThat(bindings("notifications.customer-erased.dlq"))
                .containsExactly("butiki.dlx:notifications.customer-erased");
    }

    @Test
    void riskQueueReceivesTheRiskAlertAndHasItsDeadLetterQueue() {
        assertThat(get("/api/queues/%2F/notifications.risk").get("type").asString())
                .isEqualTo("quorum");
        assertThat(bindings("notifications.risk")).containsExactly("butiki.payments:payments.risk.flagged");
        assertThat(bindings("notifications.risk.dlq")).containsExactly("butiki.dlx:notifications.risk");
    }

    @Test
    void exchangesAreDurable() {
        assertThat(get("/api/exchanges/%2F/butiki.commerce").get("type").asString())
                .isEqualTo("topic");
        assertThat(get("/api/exchanges/%2F/butiki.commerce").get("durable").asBoolean())
                .isTrue();
        assertThat(get("/api/exchanges/%2F/butiki.dlx").get("type").asString()).isEqualTo("direct");
        assertThat(get("/api/exchanges/%2F/butiki.dlx").get("durable").asBoolean())
                .isTrue();
    }

    private java.util.List<String> bindings(String queue) {
        var out = new java.util.ArrayList<String>();
        for (JsonNode binding : get("/api/queues/%2F/" + queue + "/bindings")) {
            String source = binding.get("source").asString();
            if (!source.isEmpty()) {
                out.add(source + ":" + binding.get("routing_key").asString());
            }
        }
        return out;
    }
}
