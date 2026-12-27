package ci.butiki.notifications.messaging;

import ci.butiki.notifications.TestcontainersConfiguration;
import ci.butiki.notifications.contact.OrderContacts;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Socle des tests de consommation : une seule configuration pour toutes les classes, donc un seul contexte Spring et
 * un seul consommateur sur la file (sinon un contexte resté en cache en prendrait les messages).
 */
@SpringBootTest(properties = "butiki.notifications.dispatcher.enabled=false")
@Import(TestcontainersConfiguration.class)
abstract class RabbitTestSupport {

    static final String QUEUE = "notifications.order-created";
    static final String DEAD_QUEUE = "notifications.order-created.dlq";

    static final String STATUS_QUEUE = "notifications.order-status";
    static final String STATUS_DEAD_QUEUE = "notifications.order-status.dlq";

    static final String PAYOUT_QUEUE = "notifications.payouts";
    static final String PAYOUT_DEAD_QUEUE = "notifications.payouts.dlq";

    static final String REFUND_QUEUE = "notifications.refunds";
    static final String REFUND_DEAD_QUEUE = "notifications.refunds.dlq";

    static final String READY_QUEUE = "notifications.payment-ready";
    static final String READY_DEAD_QUEUE = "notifications.payment-ready.dlq";

    static final String INVOICE_QUEUE = "notifications.subscriptions";
    static final String INVOICE_DEAD_QUEUE = "notifications.subscriptions.dlq";

    static final String ERASED_QUEUE = "notifications.customer-erased";
    static final String ERASED_DEAD_QUEUE = "notifications.customer-erased.dlq";

    static final String RISK_QUEUE = "notifications.risk";
    static final String RISK_DEAD_QUEUE = "notifications.risk.dlq";

    @Autowired
    RabbitTemplate rabbit;

    @Autowired
    AmqpAdmin admin;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MeterRegistry meters;

    /** Espion : appelle le vrai code, sauf quand un test lui fait lever une erreur. */
    @MockitoSpyBean
    OrderContacts contacts;

    @BeforeEach
    void cleanUp() {
        admin.purgeQueue(QUEUE);
        admin.purgeQueue(DEAD_QUEUE);
        admin.purgeQueue(STATUS_QUEUE);
        admin.purgeQueue(STATUS_DEAD_QUEUE);
        admin.purgeQueue(PAYOUT_QUEUE);
        admin.purgeQueue(PAYOUT_DEAD_QUEUE);
        admin.purgeQueue(REFUND_QUEUE);
        admin.purgeQueue(REFUND_DEAD_QUEUE);
        admin.purgeQueue(READY_QUEUE);
        admin.purgeQueue(READY_DEAD_QUEUE);
        admin.purgeQueue(INVOICE_QUEUE);
        admin.purgeQueue(INVOICE_DEAD_QUEUE);
        admin.purgeQueue(ERASED_QUEUE);
        admin.purgeQueue(ERASED_DEAD_QUEUE);
        admin.purgeQueue(RISK_QUEUE);
        admin.purgeQueue(RISK_DEAD_QUEUE);
        jdbc.update("delete from notifications.merchant_contacts");
        jdbc.update("delete from notifications.outgoing_messages");
        jdbc.update("delete from notifications.order_contacts");
        jdbc.update("delete from notifications.processed_events");
    }

    double count(String outcome) {
        return meters.counter("butiki.notifications.events", "queue", QUEUE, "outcome", outcome)
                .count();
    }

    static String orderCreated(UUID eventId, UUID shopId, UUID orderId, String phone) {
        return envelope(eventId, "commerce.order.created", 1, shopId)
                .formatted("""
                        {"orderId":"%s","orderNumber":"CMD-1","lines":[{"productId":"%s","quantity":1,"unitPriceAmount":1000}],\
                        "totalAmount":1000,"currency":"XOF","paymentMethod":"CASH_ON_DELIVERY","customer":{"phone":"%s"}}""".formatted(orderId, UUID.randomUUID(), phone));
    }

    /** Commande d'une boutique, avec ce que Commerce publie sur elle et sur le commerçant. */
    static String shopOrderCreated(
            UUID eventId, UUID shopId, UUID orderId, String country, String currency, String deliveryMethod) {
        return envelope(eventId, "commerce.order.created", 1, shopId)
                .formatted("""
                        {"orderId":"%s","orderNumber":"1049","totalAmount":17000,"currency":"%s",\
                        "paymentMethod":"CASH_ON_DELIVERY","customer":{"phone":"+2250712345678"},\
                        "shopName":"Chez Awa","shopSlug":"chez-awa","shopCountry":"%s",\
                        "merchant":{"phone":"+2250700000001"},"delivery":{"method":"%s","feeAmount":0}}""".formatted(orderId, currency, country, deliveryMethod));
    }

    /** Enveloppe avec un emplacement %s pour data. */
    static String envelope(UUID eventId, String type, int version, UUID shopId) {
        return """
                {"id":"%s","type":"%s","version":%d,"occurredAt":"%s","shopId":"%s","correlationId":"corr-1","data":%%s}""".formatted(eventId, type, version, Instant.now(), shopId);
    }

    void publish(String body) {
        rabbit.send("butiki.commerce", "commerce.order.created", json(body));
    }

    /** Directement dans la file, quelle que soit la clé de routage. */
    void publishToQueue(String body) {
        rabbit.send(QUEUE, json(body));
    }

    private static Message json(String body) {
        return MessageBuilder.withBody(body.getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .build();
    }
}
