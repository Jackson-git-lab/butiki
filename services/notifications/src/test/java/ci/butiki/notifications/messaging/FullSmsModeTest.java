package ci.butiki.notifications.messaging;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.notifications.NotificationsMetrics;
import ci.butiki.notifications.contact.MerchantContacts;
import ci.butiki.notifications.contact.OrderContacts;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.json.JsonMapper;

/** {@code butiki.notifications.reduced-sms=false} : un SMS à chaque étape, au client comme au commerçant. */
class FullSmsModeTest {

    private final JsonMapper json = JsonMapper.builder().build();
    private final OrderContacts contacts = mock(OrderContacts.class);
    private final OrderMessages messages = mock(OrderMessages.class);
    private final UUID shopId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();

    private EventEnvelope event(String type, String data) {
        String body =
                RabbitTestSupport.envelope(UUID.randomUUID(), type, 1, shopId).formatted(data);
        return EventEnvelope.parse(json, body.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void theCustomerHearsOfEveryStatusChange() {
        var consumer = new OrderStatusConsumer(
                json,
                TransactionOperations.withoutTransaction(),
                mock(ProcessedEvents.class),
                contacts,
                messages,
                false,
                mock(NotificationsMetrics.class));
        when(contacts.find(shopId, orderId))
                .thenReturn(Optional.of(
                        new OrderContacts.Contact("+2250712345678", "fr", "1049", "Chez Awa", "chez-awa", "HOME")));
        String data = "{\"orderId\":\"%s\",\"reason\":\"MERCHANT\",\"totalAmount\":17000,\"currency\":\"XOF\"}"
                .formatted(orderId);

        for (String status : List.of("paid", "preparing", "shipped", "delivered", "cancelled")) {
            consumer.prepare(event("commerce.order." + status, data)).run();
        }

        for (String status : List.of("paid", "preparing", "shipped", "delivered", "cancelled")) {
            verify(messages)
                    .sms(any(), eq("order-" + status), eq(OrderMessages.CUSTOMER), anyString(), anyString(), anyMap());
        }
        verify(contacts, never()).claimFollowUp(any(), any());
    }

    @Test
    void aCompletedPayoutIsTextedToo() {
        new MerchantPaymentMessages(messages, false)
                .send(
                        event("payments.payout.completed", "{}"),
                        "merchant-payout-completed",
                        new MerchantContacts.Contact("+2250700000001", "awa@example.com", "CI"),
                        Map.of(),
                        false);

        verify(messages)
                .sms(any(), anyString(), eq(OrderMessages.MERCHANT), anyString(), eq("+2250700000001"), anyMap());
    }

    @Test
    void theMerchantIsTextedEvenWithAnEmail() {
        var consumer = new OrderCreatedConsumer(
                json,
                TransactionOperations.withoutTransaction(),
                mock(ProcessedEvents.class),
                contacts,
                mock(MerchantContacts.class),
                messages,
                "pro.butiki.ci/commandes",
                false,
                mock(NotificationsMetrics.class));
        String data = """
                {"orderId":"%s","orderNumber":"1049","totalAmount":17000,"currency":"XOF",\
                "paymentMethod":"CASH_ON_DELIVERY","customer":{"phone":"+2250712345678"},\
                "merchant":{"phone":"+2250700000001","email":"awa@example.com"}}""".formatted(orderId);

        consumer.prepare(event("commerce.order.created", data)).run();

        verify(messages)
                .sms(any(), anyString(), eq(OrderMessages.MERCHANT), anyString(), eq("+2250700000001"), anyMap());
        verify(messages, never()).email(any(), anyString(), anyString(), anyString(), anyString(), anyMap());
    }
}
