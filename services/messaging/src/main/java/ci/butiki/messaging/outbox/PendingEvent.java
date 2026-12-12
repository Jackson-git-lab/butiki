package ci.butiki.messaging.outbox;

import java.util.UUID;

/**
 * Événement lu dans une table outbox, prêt à partir.
 *
 * @param envelope le message complet au format de l'enveloppe commune (contracts/events/envelope.json)
 */
record PendingEvent(UUID id, String type, String correlationId, String envelope) {}
