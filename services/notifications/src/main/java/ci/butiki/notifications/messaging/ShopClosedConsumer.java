package ci.butiki.notifications.messaging;

import ci.butiki.notifications.NotificationsMetrics;
import ci.butiki.notifications.contact.MerchantContacts;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consomme {@code payments.account.closed} : la boutique a fermé, le contact du commerçant est effacé. Pas avant, pour
 * qu'il soit encore prévenu d'un reversement ou d'un remboursement bloqué.
 */
class ShopClosedConsumer extends OrderEventConsumer {

    private static final String QUEUE = RabbitTopology.SHOP_CLOSED_QUEUE;

    private final MerchantContacts merchants;

    ShopClosedConsumer(
            JsonMapper json,
            TransactionOperations transactions,
            ProcessedEvents processedEvents,
            MerchantContacts merchants,
            NotificationsMetrics metrics) {
        super(QUEUE, json, transactions, processedEvents, metrics);
        this.merchants = merchants;
    }

    @RabbitListener(queues = QUEUE)
    void onMessage(Message message) {
        consume(message);
    }

    @Override
    boolean handles(String type) {
        return RabbitTopology.ACCOUNT_CLOSED_KEY.equals(type);
    }

    @Override
    Runnable prepare(EventEnvelope event) {
        return () -> merchants.delete(event.shopId());
    }
}
