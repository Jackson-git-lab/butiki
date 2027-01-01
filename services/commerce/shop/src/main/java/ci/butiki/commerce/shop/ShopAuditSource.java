package ci.butiki.commerce.shop;

import ci.butiki.commerce.audit.AuditCursor;
import ci.butiki.commerce.audit.AuditEntry;
import ci.butiki.commerce.audit.AuditSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Journaux des boutiques : modération, fermetures et vérifications d'identité décidées par l'équipe. */
@Component
class ShopAuditSource implements AuditSource {

    private static final String MODERATION = """
            select id, created_at as at, action, actor_account_id::text as actor, shop_id, null as target, reason
            from shop.moderation_log
            where (created_at, id) < (?, ?)
            order by created_at desc, id desc
            limit ?
            """;

    private static final String CLOSURES = """
            select id, created_at as at, action, actor_account_id::text as actor, shop_id, null as target, reason
            from shop.closure_log
            where (created_at, id) < (?, ?)
            order by created_at desc, id desc
            limit ?
            """;

    private static final String VERIFICATIONS = """
            select id, created_at as at, action, actor_account_id::text as actor, shop_id, null as target, reason
            from shop.identity_verification_log
            where actor_account_id is not null and (created_at, id) < (?, ?)
            order by created_at desc, id desc
            limit ?
            """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    ShopAuditSource(JdbcTemplate jdbc, TransactionTemplate transactions) {
        this.jdbc = jdbc;
        this.transactions = transactions;
    }

    @Override
    public List<AuditEntry> before(AuditCursor cursor, int limit) {
        return transactions.execute(tx -> {
            jdbc.queryForObject("select set_config('app.platform_read', 'on', true)", String.class);
            var entries = new ArrayList<AuditEntry>();
            entries.addAll(read(MODERATION, "SHOP_MODERATION", cursor, limit));
            entries.addAll(read(CLOSURES, "SHOP_CLOSURE", cursor, limit));
            entries.addAll(read(VERIFICATIONS, "VERIFICATION", cursor, limit));
            return AuditEntry.newest(entries, limit);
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
