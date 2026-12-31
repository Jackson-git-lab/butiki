package ci.butiki.payments.account;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.messaging.ProcessedEvents;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Une boutique fermée demande la fermeture du compte ; rouverte à temps, la demande est abandonnée. */
class ShopClosedConsumerTest {

    private final UUID shopId = UUID.randomUUID();
    private final ProcessedEvents processed = mock(ProcessedEvents.class);
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);
    private final AccountClosureStore closures = mock(AccountClosureStore.class);
    private final ShopClosedConsumer consumer =
            new ShopClosedConsumer(JsonMapper.builder().build(), processed, transactions, closures);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void runTransactions() {
        org.mockito.Mockito.doAnswer(call -> {
                    ((Consumer<TransactionStatus>) call.getArgument(0)).accept(null);
                    return null;
                })
                .when(transactions)
                .executeWithoutResult(any());
        when(processed.markProcessed(any(), any())).thenReturn(true);
    }

    private void receive(String type) {
        String body = """
                {"id":"%s","type":"%s","version":1,"shopId":"%s","data":{}}""".formatted(UUID.randomUUID(), type, shopId);
        consumer.onMessage(new Message(body.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void aClosedShopAsksForTheAccountToBeClosed() {
        receive("commerce.shop.closed");

        verify(closures).request(shopId);
        verify(closures, never()).cancel(any());
    }

    @Test
    void aReopenedShopAbandonsTheClosure() {
        receive("commerce.shop.reopened");

        verify(closures).cancel(shopId);
        verify(closures, never()).request(any());
    }
}
