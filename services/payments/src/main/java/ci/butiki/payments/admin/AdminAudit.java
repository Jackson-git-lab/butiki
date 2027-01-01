package ci.butiki.payments.admin;

import ci.butiki.payments.admin.AdminAuditController.AuditEntry;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Les journaux en ajout seul de Paiements, réunis du plus récent au plus ancien. Lecture seule. */
@Repository
class AdminAudit {

    private static final Instant END = Instant.parse("9999-01-01T00:00:00Z");
    private static final UUID HIGHEST = new UUID(-1L, -1L);

    /** L'acteur nul désigne le moteur de risque : aucun compte. */
    private static final String ENTRIES = """
            select * from (
                select id, created_at as at, 'RISK' as source, action,
                       nullif(actor_id::text, '00000000-0000-0000-0000-000000000000') as actor,
                       shop_id, case_id::text as target, reason
                from payments.risk_decisions
                union all
                select id, created_at, 'TRANSFER', kind || '_' || decision, actor_id::text,
                       shop_id, target_id::text, reason
                from payments.transfer_reviews
            ) journal
            where (at, id) < (?, ?)
            order by at desc, id desc
            limit ?
            """;

    private final JdbcTemplate jdbc;

    AdminAudit(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    List<AuditEntry> before(Instant before, UUID beforeId, int limit) {
        Instant at = before == null ? END : before;
        UUID id = before == null ? HIGHEST : beforeId == null ? new UUID(0, 0) : beforeId;
        return jdbc.query(
                ENTRIES,
                (rs, row) -> new AuditEntry(
                        rs.getObject("id", UUID.class),
                        rs.getTimestamp("at").toInstant(),
                        rs.getString("source"),
                        rs.getString("action"),
                        rs.getString("actor"),
                        rs.getObject("shop_id", UUID.class),
                        rs.getString("target"),
                        rs.getString("reason")),
                Timestamp.from(at),
                id,
                limit);
    }
}
