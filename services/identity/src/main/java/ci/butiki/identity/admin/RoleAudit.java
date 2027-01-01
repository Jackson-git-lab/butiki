package ci.butiki.identity.admin;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Les journaux en ajout seul de l'équipe, part d'Identité : rôles de plateforme et recherches de comptes. */
@Service
public class RoleAudit {

    private static final Instant END = Instant.parse("9999-01-01T00:00:00Z");
    private static final UUID HIGHEST = new UUID(-1L, -1L);

    private static final String ENTRIES = """
            select * from (
                select id, created_at as at, 'PLATFORM_ROLE' as source, coalesce(new_role, 'REMOVED') as action,
                       actor_id::text as actor, account_id::text as target, reason
                from identity.platform_role_changes
                union all
                select id, created_at, 'ACCOUNT_SEARCH', 'SEARCH', actor_id::text, account_id::text, null
                from identity.account_searches
            ) journal
            where (at, id) < (?, ?)
            order by at desc, id desc
            limit ?
            """;

    public record Line(UUID id, Instant at, String source, String action, String actor, String target, String reason) {}

    private final JdbcTemplate jdbc;

    RoleAudit(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Les {@code limit} lignes les plus récentes avant la date et l'identifiant donnés. */
    public List<Line> before(Instant before, UUID beforeId, int limit) {
        Instant at = before == null ? END : before;
        UUID id = before == null ? HIGHEST : beforeId == null ? new UUID(0, 0) : beforeId;
        return jdbc.query(
                ENTRIES,
                (rs, row) -> new Line(
                        rs.getObject("id", UUID.class),
                        rs.getTimestamp("at").toInstant(),
                        rs.getString("source"),
                        rs.getString("action"),
                        rs.getString("actor"),
                        rs.getString("target"),
                        rs.getString("reason")),
                Timestamp.from(at),
                id,
                limit);
    }
}
