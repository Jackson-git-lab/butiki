package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.tenancy.Ids;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/**
 * Événements à publier, écrits dans la transaction du changement qui les provoque (patron outbox). Le relais de
 * l'application les envoie ensuite à RabbitMQ.
 */
@Repository
class SubscriptionOutbox {

    /** Clé du MDC remplie par la trace de la requête (identifiant posé par la passerelle). */
    private static final String CORRELATION_FIELD = "X-Correlation-Id";

    private final JdbcTemplate jdbc;
    private final JsonMapper json = JsonMapper.builder().build();

    SubscriptionOutbox(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    void publish(UUID shopId, String type, Map<String, Object> data, Instant occurredAt) {
        jdbc.update(
                """
                insert into subscriptions.outbox_events (shop_id, id, type, version, payload, correlation_id, occurred_at)
                values (?, ?, ?, 1, ?::jsonb, ?, ?)
                """,
                shopId,
                Ids.next(),
                type,
                json.writeValueAsString(data),
                MDC.get(CORRELATION_FIELD),
                Timestamp.from(occurredAt));
    }
}
