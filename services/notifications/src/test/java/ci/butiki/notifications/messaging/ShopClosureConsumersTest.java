package ci.butiki.notifications.messaging;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.notifications.NotificationsMetrics;
import ci.butiki.notifications.contact.MerchantContacts;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.json.JsonMapper;

/** Boutique fermée : contact du commerçant effacé, puis avis avant l'effacement, sans le réenregistrer. */
class ShopClosureConsumersTest {

    private static final String SETTINGS = "pro.butiki.ci/parametres";

    private final UUID shopId = UUID.randomUUID();
    private final JsonMapper json = JsonMapper.builder().build();
    private final ProcessedEvents processed = mock(ProcessedEvents.class);
    private final MerchantContacts merchants = mock(MerchantContacts.class);
    private final MerchantPaymentMessages messages = mock(MerchantPaymentMessages.class);
    private final NotificationsMetrics metrics = new NotificationsMetrics(new SimpleMeterRegistry());

    @BeforeEach
    void firstDelivery() {
        when(processed.markProcessed(any(), any())).thenReturn(true);
    }

    private Message message(String type, String data) {
        String body = """
                {"id":"%s","type":"%s","version":1,"occurredAt":"2027-01-21T10:00:00Z","shopId":"%s",\
                "correlationId":"c-1","data":%s}""".formatted(UUID.randomUUID(), type, shopId, data);
        return new Message(body.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void theContactIsErasedOnceTheAccountIsClosed() {
        var consumer =
                new ShopClosedConsumer(json, TransactionOperations.withoutTransaction(), processed, merchants, metrics);

        consumer.onMessage(message("payments.account.closed", "{\"closedAt\":\"2026-12-29T10:00:00Z\"}"));

        verify(merchants).delete(shopId);
    }

    @Test
    void theOwnerIsWarnedOfTheDate() {
        var consumer = new PurgeAnnouncedConsumer(
                json, TransactionOperations.withoutTransaction(), processed, messages, SETTINGS, metrics);

        consumer.onMessage(message("commerce.shop.purge-announced", """
                {"shopName":"Chez Awa","shopCountry":"CI","purgeAt":"2027-01-28T10:00:00Z",\
                "merchant":{"phone":"+2250712345678"}}"""));

        verify(messages)
                .send(
                        any(),
                        eq("merchant-shop-purge"),
                        eq(new MerchantContacts.Contact("+2250712345678", null, "CI")),
                        eq(Map.of("shopName", "Chez Awa", "date", "28 janvier 2027", "settingsUrl", SETTINGS)),
                        eq(true));
        verify(merchants, never()).delete(any());
    }

    @Test
    void theOwnerIsWarnedThatTheirDomainStoppedWorking() {
        var consumer = new DomainFailingConsumer(
                json, TransactionOperations.withoutTransaction(), processed, messages, metrics);

        consumer.onMessage(message("commerce.shop.domain-failing", """
                {"shopName":"Chez Awa","shopCountry":"CI","host":"www.chez-awa.com",\
                "disabledFrom":"2027-01-28T10:00:00Z","merchant":{"phone":"+2250712345678"}}"""));

        verify(messages)
                .send(
                        any(),
                        eq("merchant-domain-failing"),
                        eq(new MerchantContacts.Contact("+2250712345678", null, "CI")),
                        eq(Map.of("shopName", "Chez Awa", "host", "www.chez-awa.com", "date", "28 janvier 2027")),
                        eq(true));
    }
}
