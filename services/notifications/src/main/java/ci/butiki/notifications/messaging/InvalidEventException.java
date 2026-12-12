package ci.butiki.notifications.messaging;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;

/** Message inutilisable (JSON invalide, enveloppe non conforme, version inconnue) : rejeté vers la file morte sans nouvel essai. */
class InvalidEventException extends AmqpRejectAndDontRequeueException {

    InvalidEventException(String message) {
        super(message);
    }

    InvalidEventException(String message, Throwable cause) {
        super(message, cause);
    }
}
