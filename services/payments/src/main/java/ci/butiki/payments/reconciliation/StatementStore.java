package ci.butiki.payments.reconciliation;

import ci.butiki.payments.jeko.StatementLine;
import ci.butiki.payments.jeko.StatementLine.Movement;
import ci.butiki.payments.reconciliation.StatementComparison.Expected;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

/** Mouvements attendus dans un relevé, et journal des écarts. Lit les paiements sans jamais les modifier. */
@Repository
public class StatementStore {

    /** Aussi compté en direct pour l'équipe (administration des paiements). */
    public static final String OPEN_COUNT = "select count(*) from payments.statement_gaps where resolved_at is null";

    /** Les essais récents, et ceux que le relevé nomme, quel que soit leur âge. */
    static final String PAYMENTS = """
            select 'PAYMENT' as movement, reference, provider_transaction_id as transaction_id,
                   status in ('SUCCEEDED', 'AMOUNT_MISMATCH') as moved,
                   coalesce(paid_amount, gross_amount) as amount, currency, created_at
            from payments.payments
            where shop_id = ? and purpose = 'ORDER'
              and (created_at >= ? or reference = any(?) or provider_transaction_id = any(?))
            """;

    static final String PAYOUTS = """
            select 'TRANSFER' as movement, a.reference, null as transaction_id, a.status = 'SUCCEEDED' as moved,
                   a.amount, o.currency, a.created_at
            from payments.payout_attempts a
            join payments.payouts o on o.shop_id = a.shop_id and o.id = a.payout_id
            where a.shop_id = ? and (a.created_at >= ? or a.reference = any(?))
            """;

    static final String REFUNDS = """
            select 'TRANSFER' as movement, reference, null as transaction_id, status = 'COMPLETED' as moved,
                   amount, currency, coalesce(attempt_started_at, created_at) as created_at
            from payments.refunds
            where shop_id = ? and mode = 'TRANSFER_FROM_STORE' and reference is not null
              and (coalesce(attempt_started_at, created_at) >= ? or reference = any(?))
            """;

    static final String SUBSCRIPTIONS = """
            select 'PAYMENT' as movement, reference, provider_transaction_id as transaction_id,
                   status in ('SUCCEEDED', 'AMOUNT_MISMATCH') as moved,
                   coalesce(paid_amount, gross_amount) as amount, currency, created_at
            from payments.payments
            where purpose = 'SUBSCRIPTION' and platform_country = ?
              and (created_at >= ? or reference = any(?) or provider_transaction_id = any(?))
            """;

    static final String PLATFORM_PAYOUTS = """
            select 'TRANSFER' as movement, a.reference, null as transaction_id, a.status = 'SUCCEEDED' as moved,
                   a.amount, o.currency, a.created_at
            from payments.platform_payout_attempts a
            join payments.platform_payouts o on o.id = a.payout_id
            where o.country = ? and (a.created_at >= ? or a.reference = any(?))
            """;

    static final String OLDEST_OPEN = """
            select min(movement_at) from payments.statement_gaps where account = ? and resolved_at is null
            """;

    /** Rouvre un écart résolu qui revient ; {@code opened} dit s'il est nouveau ou rouvert. */
    static final String UPSERT = """
            with previous as (
                select resolved_at from payments.statement_gaps where account = ? and kind = ? and gap_key = ?)
            insert into payments.statement_gaps (id, account, kind, gap_key, movement, reference,
                provider_transaction_id, amount, provider_amount, currency, movement_at, first_seen_at, last_seen_at)
            values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            on conflict (account, kind, gap_key) do update set
                amount = excluded.amount, provider_amount = excluded.provider_amount,
                last_seen_at = excluded.last_seen_at, resolved_at = null
            returning not exists (select 1 from previous) or exists (
                select 1 from previous where resolved_at is not null) as opened
            """;

    /** Seuls les écarts que ce relevé couvrait et ne montre plus. */
    static final String RESOLVE = """
            update payments.statement_gaps set resolved_at = ?
            where account = ? and resolved_at is null and movement_at >= ? and last_seen_at < ?
            """;

    static final String INSERT_RUN = """
            insert into payments.statement_runs (id, started_at, finished_at, accounts_read, accounts_unread, open_gaps)
            values (?, ?, ?, ?, ?, ?)
            """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    StatementStore(JdbcTemplate jdbc, TransactionTemplate transactions) {
        this.jdbc = jdbc;
        this.transactions = transactions;
    }

    List<Expected> ofShop(UUID shopId, Instant since, List<StatementLine> lines) {
        return expected(shopId, since, lines, PAYMENTS, PAYOUTS, REFUNDS);
    }

    List<Expected> ofPlatform(String country, Instant since, List<StatementLine> lines) {
        return expected(country, since, lines, SUBSCRIPTIONS, PLATFORM_PAYOUTS);
    }

    private List<Expected> expected(Object owner, Instant since, List<StatementLine> lines, String... queries) {
        String[] references = lines.stream()
                .map(StatementLine::reference)
                .filter(Objects::nonNull)
                .toArray(String[]::new);
        String[] ids = lines.stream().map(StatementLine::id).toArray(String[]::new);
        List<Expected> expected = new ArrayList<>();
        for (String query : queries) {
            expected.addAll(jdbc.query(
                    query,
                    statement -> {
                        statement.setObject(1, owner);
                        statement.setTimestamp(2, Timestamp.from(since));
                        statement.setArray(3, statement.getConnection().createArrayOf("text", references));
                        // Seuls les encaissements se retrouvent aussi par la transaction.
                        if (query.equals(PAYMENTS) || query.equals(SUBSCRIPTIONS)) {
                            statement.setArray(4, statement.getConnection().createArrayOf("text", ids));
                        }
                    },
                    StatementStore::read));
        }
        return expected;
    }

    private static Expected read(ResultSet rs, int row) throws SQLException {
        return new Expected(
                Movement.valueOf(rs.getString("movement")),
                rs.getString("reference"),
                rs.getString("transaction_id"),
                rs.getBoolean("moved"),
                rs.getLong("amount"),
                rs.getString("currency"),
                rs.getTimestamp("created_at").toInstant());
    }

    /** Date du plus ancien écart ouvert, ou {@code null}. */
    Instant oldestOpen(String account) {
        Timestamp oldest = jdbc.queryForObject(OLDEST_OPEN, Timestamp.class, account);
        return oldest == null ? null : oldest.toInstant();
    }

    /**
     * Enregistre les écarts d'un relevé lu en entier et clôt ceux qu'il ne montre plus.
     *
     * @return les écarts nouveaux ou revenus
     */
    List<StatementGap> record(String account, List<StatementGap> gaps, Instant completeSince, Instant at) {
        Timestamp now = Timestamp.from(at);
        return transactions.execute(tx -> {
            List<StatementGap> opened = new ArrayList<>();
            for (StatementGap gap : gaps) {
                Boolean isNew = jdbc.queryForObject(
                        UPSERT,
                        Boolean.class,
                        account,
                        gap.kind().name(),
                        gap.key(),
                        UUID.randomUUID(),
                        account,
                        gap.kind().name(),
                        gap.key(),
                        gap.movement().name(),
                        gap.reference(),
                        gap.transactionId(),
                        gap.amount(),
                        gap.providerAmount(),
                        gap.currency(),
                        Timestamp.from(gap.movementAt()),
                        now,
                        now);
                if (Boolean.TRUE.equals(isNew)) {
                    opened.add(gap);
                }
            }
            jdbc.update(RESOLVE, now, account, Timestamp.from(completeSince), now);
            return opened;
        });
    }

    long openCount() {
        return jdbc.queryForObject(OPEN_COUNT, Long.class);
    }

    void saveRun(Instant startedAt, Instant finishedAt, int read, int unread) {
        jdbc.update(
                INSERT_RUN,
                UUID.randomUUID(),
                Timestamp.from(startedAt),
                Timestamp.from(finishedAt),
                read,
                unread,
                openCount());
    }
}
