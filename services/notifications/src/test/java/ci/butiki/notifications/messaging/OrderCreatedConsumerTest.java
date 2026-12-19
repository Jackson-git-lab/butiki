package ci.butiki.notifications.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderCreatedConsumerTest extends RabbitTestSupport {

    private final UUID shopId = UUID.randomUUID();

    @Test
    void recordsTheCustomerContact() {
        UUID orderId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        double processed = count("processed");

        publish(orderCreated(eventId, shopId, orderId, "+2250712345678"));

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(contacts.find(shopId, orderId)).get().satisfies(contact -> {
                assertThat(contact.phone()).isEqualTo("+2250712345678");
                assertThat(contact.locale()).isEqualTo("fr");
            });
            assertThat(count("processed")).isEqualTo(processed + 1);
        });
        assertThat(jdbc.queryForObject(
                        "select count(*) from notifications.processed_events where consumer = ? and event_id = ?",
                        Integer.class,
                        QUEUE,
                        eventId))
                .isEqualTo(1);
    }

    @Test
    void aDiscountInTheEventIsIgnoredWithoutError() {
        UUID orderId = UUID.randomUUID();
        double processed = count("processed");
        String body =
                envelope(UUID.randomUUID(), "commerce.order.created", 1, shopId).formatted("""
                        {"orderId":"%s","orderNumber":"1049","totalAmount":9000,"currency":"XOF",\
                        "paymentMethod":"CASH_ON_DELIVERY","customer":{"phone":"+2250712345678"},\
                        "discountAmount":1000,"promoCode":"BIENVENUE10"}""".formatted(orderId));

        publish(body);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(contacts.find(shopId, orderId)).isPresent();
            assertThat(count("processed")).isEqualTo(processed + 1);
        });
    }

    @Test
    void languageFollowsTheCountryOfThePhone() {
        UUID orderId = UUID.randomUUID();

        publish(orderCreated(UUID.randomUUID(), shopId, orderId, "+256772123456"));

        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(contacts.find(shopId, orderId))
                        .get()
                        .extracting(c -> c.locale())
                        .isEqualTo("en"));
    }

    @Test
    void sameEventTwiceIsProcessedOnce() {
        UUID orderId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        double duplicates = count("duplicate");
        String body = orderCreated(eventId, shopId, orderId, "+2250712345678");

        publish(body);
        publish(body);

        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(count("duplicate")).isEqualTo(duplicates + 1));
        assertThat(jdbc.queryForObject(
                        "select count(*) from notifications.order_contacts where order_id = ?", Integer.class, orderId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "select count(*) from notifications.processed_events where event_id = ?",
                        Integer.class,
                        eventId))
                .isEqualTo(1);
    }

    @Test
    void otherEventTypeIsAcknowledgedAndCounted() {
        double ignored = count("ignored");
        String body = envelope(UUID.randomUUID(), "commerce.order.paid", 1, shopId)
                .formatted("{\"orderId\":\"%s\",\"orderNumber\":\"CMD-1\"}".formatted(UUID.randomUUID()));

        publishToQueue(body);

        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(count("ignored")).isEqualTo(ignored + 1));
        assertThat(admin.getQueueInfo(DEAD_QUEUE).getMessageCount()).isZero();
        assertThat(admin.getQueueInfo(QUEUE).getMessageCount()).isZero();
    }
}
