package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.Ids;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/** Événements des boutiques, écrits dans la transaction du changement (patron outbox). */
@Repository
class ShopOutbox {

    private static final String CORRELATION_FIELD = "X-Correlation-Id";

    private final JdbcTemplate jdbc;
    private final JsonMapper json = JsonMapper.builder().build();

    ShopOutbox(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    void publish(UUID shopId, String type, Map<String, ?> data, Instant occurredAt) {
        jdbc.update(
                """
                insert into shop.outbox_events (shop_id, id, type, version, payload, correlation_id, occurred_at)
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
