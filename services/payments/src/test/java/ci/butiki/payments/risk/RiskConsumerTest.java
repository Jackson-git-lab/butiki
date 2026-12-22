package ci.butiki.payments.risk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ci.butiki.payments.secrets.NumberFingerprint;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import tools.jackson.databind.json.JsonMapper;

class RiskConsumerTest {

    private static final String ENVELOPE = """
            {"id":"%s","type":"%s","version":1,"occurredAt":"2026-12-20T10:00:00Z","shopId":"%s","data":%s}
            """;

    private final NumberFingerprint fingerprint = mock(NumberFingerprint.class);
    private final RiskConsumer consumer;
    private final UUID shop = UUID.randomUUID();
    private final UUID order = UUID.randomUUID();

    RiskConsumerTest() {
        when(fingerprint.of(anyString()))
                .thenAnswer(
                        call -> "h:" + Integer.toHexString(call.getArgument(0).hashCode()));
        consumer = new RiskConsumer(JsonMapper.builder().build(), null, null, null, new RiskHashes(fingerprint));
    }

    private RiskEvent parse(String type, String data) {
        return consumer.parse(
                ENVELOPE.formatted(UUID.randomUUID(), type, shop, data).getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void anOrderKeepsOnlyFingerprintsOfTheNumberTheNameAndTheAddress() {
        String ip = "a".repeat(64);
        RiskEvent e = parse("commerce.order.created", """
                {"orderId":"%s","orderNumber":"CA-1","totalAmount":12000,"currency":"XOF","paymentMethod":"WAVE",
                 "clientIpHash":"%s","customer":{"phone":"+225 07 00 00 00 01","name":"Awa  KONÉ"},"lines":[]}
                """.formatted(order, ip));
        assertThat(e.kind()).isEqualTo(RiskEvent.Kind.ORDER_CREATED);
        assertThat(e.orderId()).isEqualTo(order);
        assertThat(e.amount()).isEqualTo(12000L);
        assertThat(e.ipHash()).isEqualTo(ip);
        assertThat(e.phoneHash()).startsWith("h:").doesNotContain("0700");
        assertThat(e.toString()).doesNotContain("Awa").doesNotContain("0700").doesNotContain("+225");
        // Même numéro écrit autrement, même nom écrit autrement : mêmes empreintes.
        RiskEvent again = parse("commerce.order.created", """
                {"orderId":"%s","totalAmount":1,"currency":"XOF","paymentMethod":"WAVE",
                 "customer":{"phone":"+2250700000001","name":"awa koné"}}
                """.formatted(UUID.randomUUID()));
        assertThat(again.phoneHash()).isEqualTo(e.phoneHash());
        assertThat(again.nameHash()).isEqualTo(e.nameHash());
        assertThat(again.ipHash()).isNull();
    }

    @Test
    void aMalformedAddressHashIsIgnored() {
        RiskEvent e = parse("commerce.order.created", """
                {"orderId":"%s","totalAmount":1,"currency":"XOF","paymentMethod":"WAVE","clientIpHash":"203.0.113.9",
                 "customer":{"phone":"+2250700000001"}}
                """.formatted(order));
        assertThat(e.ipHash()).isNull();
    }

    @Test
    void theOtherKindsAreRead() {
        UUID payment = UUID.randomUUID();
        RiskEvent failed = parse(
                "payments.payment.failed",
                "{\"paymentId\":\"%s\",\"orderId\":\"%s\",\"provider\":\"WAVE\",\"reason\":\"DECLINED\"}"
                        .formatted(payment, order));
        assertThat(failed.kind()).isEqualTo(RiskEvent.Kind.PAYMENT_FAILED);
        assertThat(failed.reason()).isEqualTo("DECLINED");
        assertThat(failed.paymentId()).isEqualTo(payment);
        RiskEvent confirmed = parse(
                "payments.payment.confirmed",
                ("{\"paymentId\":\"%s\",\"orderId\":\"%s\",\"provider\":\"WAVE\",\"amount\":900,\"currency\":\"XOF\","
                                + "\"purpose\":\"ORDER\"}")
                        .formatted(payment, order));
        assertThat(confirmed.amount()).isEqualTo(900L);
        RiskEvent cancelled =
                parse("commerce.order.cancelled", "{\"orderId\":\"%s\",\"reason\":\"CUSTOMER\"}".formatted(order));
        assertThat(cancelled.kind()).isEqualTo(RiskEvent.Kind.ORDER_CANCELLED);
        RiskEvent refunded = parse(
                "commerce.order.refunded",
                "{\"orderId\":\"%s\",\"orderNumber\":\"CA-1\",\"mode\":\"TRANSFER_FROM_STORE\",\"totalAmount\":900,\"currency\":\"XOF\"}"
                        .formatted(order));
        assertThat(refunded.paymentId()).isNull();
        assertThat(refunded.amount()).isEqualTo(900L);
    }

    @Test
    void aSubscriptionPaymentIsIgnored() {
        String data = "{\"paymentId\":\"%s\",\"orderId\":\"%s\",\"provider\":\"WAVE\",\"reason\":\"DECLINED\","
                + "\"purpose\":\"SUBSCRIPTION\"}";
        assertThat(parse("payments.payment.failed", data.formatted(UUID.randomUUID(), order)))
                .isNull();
        assertThat(parse(
                        "payments.payment.confirmed",
                        data.formatted(UUID.randomUUID(), order).replace("DECLINED", "x")))
                .isNull();
    }

    @Test
    void anotherTypeIsIgnoredAndAnUnreadableMessageGoesToTheDeadLetterQueue() {
        assertThat(parse("commerce.order.paid", "{}")).isNull();
        assertThatThrownBy(() -> consumer.parse("pas du json".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThatThrownBy(() -> parse("commerce.order.cancelled", "{\"reason\":\"CUSTOMER\"}"))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class)
                .hasMessageNotContaining("CUSTOMER");
        String wrongVersion = ENVELOPE.formatted(UUID.randomUUID(), "commerce.order.cancelled", shop, "{}")
                .replace("\"version\":1", "\"version\":2");
        assertThatThrownBy(() -> consumer.parse(wrongVersion.getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }
}
