package ci.butiki.commerce.catalog;

import ci.butiki.commerce.audit.AuditCursor;
import ci.butiki.commerce.audit.AuditEntry;
import ci.butiki.commerce.audit.AuditSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Décisions de l'équipe sur les signalements et les produits. */
@Component
class ModerationAuditSource implements AuditSource {

    private static final String DECISIONS = """
            select id, created_at as at, action, actor_account_id::text as actor, shop_id, product_id::text as target, reason
            from catalog.product_moderation_log
            where (created_at, id) < (?, ?)
            order by created_at desc, id desc
            limit ?
            """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    ModerationAuditSource(JdbcTemplate jdbc, TransactionTemplate transactions) {
        this.jdbc = jdbc;
        this.transactions = transactions;
    }

    @Override
    public List<AuditEntry> before(AuditCursor cursor, int limit) {
        return transactions.execute(tx -> {
            jdbc.queryForObject("select set_config('app.platform_read', 'on', true)", String.class);
            return read(DECISIONS, "PRODUCT_MODERATION", cursor, limit);
        });
    }

    private List<AuditEntry> read(String sql, String source, AuditCursor cursor, int limit) {
        return jdbc.query(sql, (rs, row) -> entry(rs, source), cursor.timestamp(), cursor.id(), limit);
    }

    private static AuditEntry entry(ResultSet rs, String source) throws SQLException {
        return new AuditEntry(
                rs.getObject("id", UUID.class),
                rs.getTimestamp("at").toInstant(),
                source,
                rs.getString("action"),
                rs.getString("actor"),
                rs.getObject("shop_id", UUID.class),
                rs.getString("target"),
                rs.getString("reason"));
    }
}
