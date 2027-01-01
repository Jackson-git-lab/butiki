package ci.butiki.commerce.subscriptions;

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

/** Changements d'offres et de prix, et périodes payées hors ligne saisies par l'équipe. */
@Component
class SubscriptionAuditSource implements AuditSource {

    private static final String PLANS = """
            select id, created_at as at, action, actor_account_id::text as actor, null::uuid as shop_id, plan_code as target, reason
            from subscriptions.plan_changes
            where (created_at, id) < (?, ?)
            order by created_at desc, id desc
            limit ?
            """;

    private static final String MANUAL_PERIODS = """
            select id, at, 'MANUAL_PERIOD' as action, actor, shop_id, null as target, null as reason
            from (select md5(shop_id::text || ':' || position)::uuid as id, at, actor, shop_id
                  from subscriptions.subscription_events
                  where type = 'PAID' and detail->>'method' = 'MANUAL') manual
            where (at, id) < (?, ?)
            order by at desc, id desc
            limit ?
            """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    SubscriptionAuditSource(JdbcTemplate jdbc, TransactionTemplate transactions) {
        this.jdbc = jdbc;
        this.transactions = transactions;
    }

    @Override
    public List<AuditEntry> before(AuditCursor cursor, int limit) {
        return transactions.execute(tx -> {
            jdbc.queryForObject("select set_config('app.platform_read', 'on', true)", String.class);
            var entries = new ArrayList<AuditEntry>();
            entries.addAll(read(PLANS, "PLAN", cursor, limit));
            entries.addAll(read(MANUAL_PERIODS, "SUBSCRIPTION", cursor, limit));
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
