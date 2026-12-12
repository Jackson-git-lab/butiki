package ci.butiki.payments.webhook;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Accès à {@code payments.webhook_inbox}. */
@Repository
class WebhookInbox {

    private static final String INSERT = """
            insert into payments.webhook_inbox (shop_id, id, event, dedup_key, body, next_attempt_at)
            values (?, ?, ?, ?, ?::jsonb, ?)
            on conflict (shop_id, dedup_key) do nothing
            """;

    /** Tâche transversale : le prochain webhook à traiter, toutes boutiques confondues. */
    private static final String CLAIM_DUE = """
            update payments.webhook_inbox set attempts = attempts + 1, next_attempt_at = ?
            where (shop_id, id) in (
                select shop_id, id from payments.webhook_inbox
                where processed_at is null and next_attempt_at <= ?
                order by next_attempt_at limit 1
                for update skip locked)
            returning shop_id, id, event, body::text, attempts
            """;

    private static final String DONE = """
            update payments.webhook_inbox set processed_at = ?, last_error = ? where shop_id = ? and id = ?
            """;

    private static final String POSTPONE = """
            update payments.webhook_inbox set next_attempt_at = ?, last_error = ? where shop_id = ? and id = ?
            """;

    private static final String PURGE = "delete from payments.webhook_inbox where received_at < ?";

    private final JdbcTemplate jdbc;
    private final Clock clock;

    WebhookInbox(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    record Entry(UUID shopId, UUID id, String event, String body, int attempts) {}

    /** Sans effet si le même webhook a déjà été reçu. */
    void add(UUID shopId, String event, String dedupKey, String body) {
        jdbc.update(INSERT, shopId, UUID.randomUUID(), event, dedupKey, body, Timestamp.from(clock.instant()));
    }

    /** Réserve le webhook pendant {@code lease} : après une panne, il revient à la fin de cette durée. */
    Optional<Entry> claimDue(Duration lease) {
        Instant now = clock.instant();
        return jdbc
                .query(
                        CLAIM_DUE,
                        (rs, row) -> new Entry(
                                rs.getObject("shop_id", UUID.class),
                                rs.getObject("id", UUID.class),
                                rs.getString("event"),
                                rs.getString("body"),
                                rs.getInt("attempts")),
                        Timestamp.from(now.plus(lease)),
                        Timestamp.from(now))
                .stream()
                .findFirst();
    }

    /** @param error cause d'un abandon, ou {@code null} si le traitement a réussi */
    void done(Entry entry, String error) {
        jdbc.update(DONE, Timestamp.from(clock.instant()), error, entry.shopId(), entry.id());
    }

    void postpone(Entry entry, Duration delay, String error) {
        jdbc.update(POSTPONE, Timestamp.from(clock.instant().plus(delay)), error, entry.shopId(), entry.id());
    }

    int purge(Instant before) {
        return jdbc.update(PURGE, Timestamp.from(before));
    }
}
