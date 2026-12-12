package ci.butiki.notifications.messaging;

import ci.butiki.notifications.NotificationsMetrics;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consommation d'un événement de commande. Ne fait qu'écrire en base, dans une seule transaction (marque de
 * dédoublonnage + effets) ; l'envoi des messages est le travail du répartiteur. L'accusé de réception part après la
 * validation de la transaction.
 *
 * <p>Message inutilisable (JSON invalide, enveloppe non conforme, version inconnue) : rejeté tout de suite vers la
 * file morte. Autre type d'événement : accusé et compté. Erreur passagère (base indisponible) : le conteneur réessaie
 * 3 fois (1 s, 2 s), puis rejette vers la file morte.
 */
abstract class OrderEventConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(OrderEventConsumer.class);

    private final String queue;
    private final JsonMapper json;
    private final TransactionOperations transactions;
    private final ProcessedEvents processedEvents;
    private final NotificationsMetrics metrics;

    OrderEventConsumer(
            String queue,
            JsonMapper json,
            TransactionOperations transactions,
            ProcessedEvents processedEvents,
            NotificationsMetrics metrics) {
        this.queue = queue;
        this.json = json;
        this.transactions = transactions;
        this.processedEvents = processedEvents;
        this.metrics = metrics;
    }

    /** Vrai si ce consommateur traite ce type d'événement. */
    abstract boolean handles(String type);

    /**
     * Lit les données de l'événement et renvoie les écritures à faire dans la transaction.
     *
     * @throws InvalidEventException si les données sont inutilisables
     */
    abstract Runnable prepare(EventEnvelope event);

    final void consume(Message message) {
        EventEnvelope event;
        Runnable effects;
        try {
            event = EventEnvelope.parse(json, message.getBody());
            if (!handles(event.type())) {
                metrics.event(queue, "ignored");
                LOG.warn("Événement {} ignoré : type {} non géré", event.id(), event.type());
                return;
            }
            if (event.version() != 1) {
                throw new InvalidEventException("Version inconnue : " + event.version());
            }
            effects = prepare(event);
        } catch (InvalidEventException e) {
            metrics.event(queue, "rejected");
            LOG.warn("Message rejeté vers la file morte : {}", e.getMessage());
            throw e;
        }

        Boolean first = transactions.execute(status -> {
            if (!processedEvents.markProcessed(queue, event.id())) {
                return false;
            }
            effects.run();
            return true;
        });
        if (Boolean.TRUE.equals(first)) {
            metrics.event(queue, "processed");
        } else {
            metrics.event(queue, "duplicate");
            LOG.info("Événement {} déjà traité", event.id());
        }
    }

    static UUID orderId(JsonNode data) {
        try {
            return UUID.fromString(data.path("orderId").asString(""));
        } catch (IllegalArgumentException e) {
            throw new InvalidEventException("orderId invalide", e);
        }
    }

    static String required(JsonNode data, String field) {
        String value = data.path(field).asString("");
        if (value.isBlank()) {
            throw new InvalidEventException(field + " absent");
        }
        return value;
    }

    /** Valeur d'un champ facultatif, ou {@code null}. */
    static String optional(JsonNode data, String field) {
        String value = data.path(field).asString("");
        return value.isBlank() ? null : value;
    }

    static long amount(JsonNode data, String field) {
        JsonNode value = data.path(field);
        if (!value.isIntegralNumber() || value.asLong() < 0) {
            throw new InvalidEventException(field + " absent ou invalide");
        }
        return value.asLong();
    }
}
