package ci.butiki.notifications.messaging;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Enveloppe commune des événements (contracts/events/envelope.json). */
record EventEnvelope(
        UUID id, String type, int version, Instant occurredAt, UUID shopId, String correlationId, JsonNode data) {

    /** @throws InvalidEventException si le corps n'est pas du JSON ou ne respecte pas l'enveloppe */
    static EventEnvelope parse(JsonMapper mapper, byte[] body) {
        JsonNode root;
        try {
            root = mapper.readTree(body);
        } catch (JacksonException e) {
            throw new InvalidEventException("JSON invalide", e);
        }
        if (root == null || !root.isObject()) {
            throw new InvalidEventException("L'enveloppe doit être un objet JSON");
        }
        JsonNode data = root.get("data");
        if (data == null || !data.isObject()) {
            throw new InvalidEventException("Enveloppe : data absent ou invalide");
        }
        try {
            return new EventEnvelope(
                    UUID.fromString(text(root, "id")),
                    text(root, "type"),
                    version(root),
                    Instant.parse(text(root, "occurredAt")),
                    UUID.fromString(text(root, "shopId")),
                    text(root, "correlationId"),
                    data);
        } catch (IllegalArgumentException | DateTimeParseException e) {
            throw new InvalidEventException("Enveloppe non conforme : " + e.getMessage(), e);
        }
    }

    private static int version(JsonNode root) {
        JsonNode value = root.get("version");
        if (value == null || !value.isInt() || value.asInt() < 1) {
            return fail("version");
        }
        return value.asInt();
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isString() || value.asString().isBlank()) {
            return fail(field);
        }
        return value.asString();
    }

    private static <T> T fail(String field) {
        throw new InvalidEventException("Enveloppe : champ " + field + " absent ou invalide");
    }
}
