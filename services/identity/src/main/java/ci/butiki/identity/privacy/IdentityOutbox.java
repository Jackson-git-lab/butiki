package ci.butiki.identity.privacy;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/** Événements d'Identité, écrits dans la transaction du changement (patron outbox). */
@Repository
class IdentityOutbox {

    /** Un événement de compte ne concerne aucune boutique (docs/evenements.md). */
    static final UUID NO_SHOP = new UUID(0, 0);

    private static final String CORRELATION_FIELD = "X-Correlation-Id";

    private final JdbcTemplate jdbc;
    private final JsonMapper json = JsonMapper.builder().build();

    IdentityOutbox(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    void publish(String type, Map<String, ?> data, Instant occurredAt) {
        jdbc.update(
                """
                insert into identity.outbox_events (shop_id, id, type, version, payload, correlation_id, occurred_at)
                values (?, ?, ?, 1, ?::jsonb, ?, ?)
                """,
                NO_SHOP,
                UUID.randomUUID(),
                type,
                json.writeValueAsString(data),
                MDC.get(CORRELATION_FIELD),
                Timestamp.from(occurredAt));
    }
}
