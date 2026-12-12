package ci.butiki.messaging.outbox;

import java.util.List;

/** Envoie un lot d'événements au courtier ; lève une exception si un seul n'est pas confirmé. */
interface EventPublisher {

    void publish(List<PendingEvent> events);
}
