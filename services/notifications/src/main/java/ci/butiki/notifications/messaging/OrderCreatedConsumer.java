package ci.butiki.notifications.messaging;

import ci.butiki.notifications.Countries;
import ci.butiki.notifications.NotificationsMetrics;
import ci.butiki.notifications.contact.OrderContacts;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consomme {@code commerce.order.created} : enregistre le contact du client. Ne fait qu'écrire en base, dans une seule
 * transaction (marque de dédoublonnage + effets) ; l'envoi des messages est le travail du répartiteur. L'accusé de
 * réception part après la validation de la transaction.
 *
 * <p>Message inutilisable (JSON invalide, enveloppe non conforme, version inconnue) : rejeté tout de suite vers la
 * file morte. Autre type d'événement : accusé et compté. Erreur passagère (base indisponible) : le conteneur réessaie
 * 3 fois (1 s, 2 s), puis rejette vers la file morte.
 */
class OrderCreatedConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(OrderCreatedConsumer.class);

    static final String TYPE = RabbitTopology.ORDER_CREATED_KEY;
    private static final String QUEUE = RabbitTopology.ORDER_CREATED_QUEUE;

    private final JsonMapper json;
    private final TransactionOperations transactions;
    private final ProcessedEvents processedEvents;
    private final OrderContacts contacts;
    private final NotificationsMetrics metrics;

    OrderCreatedConsumer(
            JsonMapper json,
            TransactionOperations transactions,
            ProcessedEvents processedEvents,
            OrderContacts contacts,
            NotificationsMetrics metrics) {
        this.json = json;
        this.transactions = transactions;
        this.processedEvents = processedEvents;
        this.contacts = contacts;
        this.metrics = metrics;
    }

    @RabbitListener(queues = QUEUE)
    void onMessage(Message message) {
        EventEnvelope event;
        OrderCreated order;
        try {
            event = EventEnvelope.parse(json, message.getBody());
            if (!TYPE.equals(event.type())) {
                metrics.event(QUEUE, "ignored");
                LOG.warn("Événement {} ignoré : type {} non géré", event.id(), event.type());
                return;
            }
            if (event.version() != 1) {
                throw new InvalidEventException("Version inconnue : " + event.version());
            }
            order = OrderCreated.of(event.data());
        } catch (InvalidEventException e) {
            metrics.event(QUEUE, "rejected");
            LOG.warn("Message rejeté vers la file morte : {}", e.getMessage());
            throw e;
        }

        Boolean first = transactions.execute(status -> {
            if (!processedEvents.markProcessed(QUEUE, event.id())) {
                return false;
            }
            contacts.save(event.shopId(), order.orderId(), order.phone(), Countries.languageOf(order.phone()));
            return true;
        });
        if (Boolean.TRUE.equals(first)) {
            metrics.event(QUEUE, "processed");
        } else {
            metrics.event(QUEUE, "duplicate");
            LOG.info("Événement {} déjà traité", event.id());
        }
    }

    /** Ce qui nous sert dans {@code commerce.order.created} : la commande et le téléphone du client. */
    private record OrderCreated(UUID orderId, String phone) {

        static OrderCreated of(JsonNode data) {
            try {
                String phone = data.path("customer").path("phone").asString("");
                if (phone.isBlank()) {
                    throw new InvalidEventException("customer.phone absent");
                }
                return new OrderCreated(UUID.fromString(data.path("orderId").asString("")), phone);
            } catch (IllegalArgumentException e) {
                throw new InvalidEventException("orderId invalide", e);
            }
        }
    }
}
