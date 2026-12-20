package ci.butiki.messaging.outbox;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Accès SQL aux tables outbox (mêmes colonnes partout).
 *
 * <p>{@code FOR UPDATE SKIP LOCKED} : deux instances d'un service peuvent relayer en même temps, chacune prend
 * des lignes différentes au lieu de s'attendre ou de publier deux fois le même lot.
 */
class OutboxStore {

    private static final Pattern TABLE = Pattern.compile("^[a-z_]+\\.[a-z_]+$");

    private final JdbcTemplate jdbc;

    OutboxStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Verrouille et renvoie les plus anciens événements non publiés ; à appeler dans une transaction. */
    List<PendingEvent> lockBatch(String table, int limit) {
        return jdbc.query(
                """
                select id, type, correlation_id,
                       jsonb_build_object(
                           'id', id,
                           'type', type,
                           'version', version,
                           'occurredAt', to_char(occurred_at at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'),
                           'shopId', shop_id,
                           'correlationId', coalesce(correlation_id, id::text),
                           'data', payload)::text as envelope
                from %s
                where published_at is null
                order by occurred_at
                limit ?
                for update skip locked
                """.formatted(checked(table)),
                (rs, row) -> new PendingEvent(
                        rs.getObject("id", UUID.class),
                        rs.getString("type"),
                        rs.getString("correlation_id"),
                        rs.getString("envelope")),
                limit);
    }

    void markPublished(String table, List<UUID> ids) {
        jdbc.update("update %s set published_at = now() where id = any(?)".formatted(checked(table)), (Object)
                ids.toArray(UUID[]::new));
    }

    /**
     * Supprime au plus {@code limit} événements publiés avant {@code cutoff} ; ceux non publiés ne sont jamais
     * touchés. Les lignes verrouillées par un autre passage sont laissées à celui-ci.
     */
    int purgePublished(String table, Instant cutoff, int limit) {
        String name = checked(table);
        return jdbc.update("""
                delete from %1$s where id in (
                    select id from %1$s where published_at is not null and published_at < ?
                    order by published_at limit ? for update skip locked)
                """.formatted(name), Timestamp.from(cutoff), limit);
    }

    long countPending(String table) {
        Long count = jdbc.queryForObject(
                "select count(*) from %s where published_at is null".formatted(checked(table)), Long.class);
        return count == null ? 0 : count;
    }

    /** Le nom vient de la configuration, jamais d'une requête ; vérifié quand même avant d'entrer dans le SQL. */
    private static String checked(String table) {
        if (!TABLE.matcher(table).matches()) {
            throw new IllegalArgumentException("Nom de table outbox invalide : " + table);
        }
        return table;
    }
}
