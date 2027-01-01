package ci.butiki.commerce.orders;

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

/** Recherches et lectures de commandes par l'équipe ; l'empreinte de la recherche ne sort pas. */
@Component
class SupportAuditSource implements AuditSource {

    private static final String ACCESSES = """
            select id, created_at as at, action, actor_account_id::text as actor, shop_id, order_id::text as target, null as reason
            from orders.support_access_log
            where (created_at, id) < (?, ?)
            order by created_at desc, id desc
            limit ?
            """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    SupportAuditSource(JdbcTemplate jdbc, TransactionTemplate transactions) {
        this.jdbc = jdbc;
        this.transactions = transactions;
    }

    @Override
    public List<AuditEntry> before(AuditCursor cursor, int limit) {
        return transactions.execute(tx -> {
            jdbc.queryForObject("select set_config('app.platform_read', 'on', true)", String.class);
            return read(ACCESSES, "SUPPORT_ACCESS", cursor, limit);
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
