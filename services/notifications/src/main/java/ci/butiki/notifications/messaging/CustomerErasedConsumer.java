package ci.butiki.notifications.messaging;

import ci.butiki.notifications.NotificationsMetrics;
import ci.butiki.notifications.contact.OrderContacts;
import ci.butiki.notifications.dispatch.OutgoingMessageStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consomme {@code commerce.customer.erased} : le numéro du client est retrouvé par ses commandes, les messages qui
 * l'attendaient sont annulés, puis le numéro est retiré des contacts. L'événement ne porte aucun contact.
 */
class CustomerErasedConsumer extends OrderEventConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(CustomerErasedConsumer.class);

    private static final String QUEUE = RabbitTopology.CUSTOMER_ERASED_QUEUE;

    private final OrderContacts contacts;
    private final OutgoingMessageStore store;

    CustomerErasedConsumer(
            JsonMapper json,
            TransactionOperations transactions,
            ProcessedEvents processedEvents,
            OrderContacts contacts,
            OutgoingMessageStore store,
            NotificationsMetrics metrics) {
        super(QUEUE, json, transactions, processedEvents, metrics);
        this.contacts = contacts;
        this.store = store;
    }

    @RabbitListener(queues = QUEUE)
    void onMessage(Message message) {
        consume(message);
    }

    @Override
    boolean handles(String type) {
        return RabbitTopology.CUSTOMER_ERASED_KEY.equals(type);
    }

    @Override
    Runnable prepare(EventEnvelope event) {
        List<UUID> orderIds = orderIds(event.data());
        return () -> {
            Set<String> phones = contacts.erase(event.shopId(), orderIds);
            int cancelled = store.cancelCustomerMessages(event.shopId(), phones);
            LOG.info("Événement {} : client effacé, {} message(s) annulé(s)", event.id(), cancelled);
        };
    }

    private static List<UUID> orderIds(JsonNode data) {
        JsonNode ids = data.path("orderIds");
        if (!ids.isArray() || ids.isEmpty()) {
            throw new InvalidEventException("orderIds absent");
        }
        List<UUID> result = new ArrayList<>();
        for (JsonNode id : ids) {
            try {
                result.add(UUID.fromString(id.asString("")));
            } catch (IllegalArgumentException e) {
                throw new InvalidEventException("orderIds invalide", e);
            }
        }
        return result;
    }
}
