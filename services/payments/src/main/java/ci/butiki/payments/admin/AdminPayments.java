package ci.butiki.payments.admin;

import ci.butiki.payments.account.AccountStatus;
import ci.butiki.payments.admin.AdminViews.AdminAccount;
import ci.butiki.payments.admin.AdminViews.AdminAccountPage;
import ci.butiki.payments.admin.AdminViews.AdminJournalEntry;
import ci.butiki.payments.admin.AdminViews.AdminPayment;
import ci.butiki.payments.admin.AdminViews.AdminPayout;
import ci.butiki.payments.admin.AdminViews.AdminPayoutDetail;
import ci.butiki.payments.admin.AdminViews.AdminPayoutPage;
import ci.butiki.payments.admin.AdminViews.AdminPlatformPayout;
import ci.butiki.payments.admin.AdminViews.AdminPlatformPayoutPage;
import ci.butiki.payments.admin.AdminViews.AdminRefund;
import ci.butiki.payments.admin.AdminViews.AdminRefundPage;
import ci.butiki.payments.admin.AdminViews.AdminSummary;
import ci.butiki.payments.admin.AdminViews.AdminTransaction;
import ci.butiki.payments.admin.AdminViews.AdminTransactionDetail;
import ci.butiki.payments.admin.AdminViews.AdminTransactionPage;
import ci.butiki.payments.admin.AdminViews.AdminTransferAttempt;
import ci.butiki.payments.admin.AdminViews.AdminTransferSummary;
import ci.butiki.payments.payment.PaymentStatus;
import ci.butiki.payments.payment.Purpose;
import ci.butiki.payments.payout.BlockedReason;
import ci.butiki.payments.payout.PayoutStatus;
import ci.butiki.payments.platformpayout.PlatformBlockedReason;
import ci.butiki.payments.platformpayout.PlatformPayoutStatus;
import ci.butiki.payments.reconciliation.Reconciliation;
import ci.butiki.payments.reconciliation.StatementStore;
import ci.butiki.payments.refund.RefundBlockedReason;
import ci.butiki.payments.refund.RefundCause;
import ci.butiki.payments.refund.RefundMode;
import ci.butiki.payments.refund.RefundStatus;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lecture des paiements pour l'équipe Butiki : rien n'est modifié. Contrairement au reste du service, les listes
 * couvrent toutes les boutiques ; le détail reste lié à une boutique.
 */
@Repository
class AdminPayments {

    /** Sans raison sociale ni numéro : rien qui identifie le commerçant. */
    static final String ACCOUNTS = """
            select a.shop_id, a.country, a.status, a.updated_at
            from payments.merchant_accounts a
            """;

    static final String TRANSACTIONS = """
            select p.*, m.business_name as shop_name
            from payments.payments p
            left join payments.merchant_accounts m on m.shop_id = p.shop_id
            """;

    static final String PAYOUTS = """
            select o.*, m.business_name as shop_name, a.reference, a.provider_transfer_id
            from payments.payouts o
            left join payments.merchant_accounts m on m.shop_id = o.shop_id
            left join lateral (
                select reference, provider_transfer_id from payments.payout_attempts
                where shop_id = o.shop_id and payout_id = o.id order by number desc limit 1) a on true
            """;

    static final String REFUNDS = """
            select r.*, m.business_name as shop_name
            from payments.refunds r
            left join payments.merchant_accounts m on m.shop_id = r.shop_id
            """;

    static final String PLATFORM_PAYOUTS = """
            select o.*, a.reference, a.provider_transfer_id
            from payments.platform_payouts o
            left join lateral (
                select reference, provider_transfer_id from payments.platform_payout_attempts
                where payout_id = o.id order by number desc limit 1) a on true
            """;

    static final String JOURNAL = """
            select type, detail, at from payments.payment_events
            where shop_id = ? and payment_id = ? order by position
            """;

    static final String ATTEMPTS = """
            select * from payments.payout_attempts where shop_id = ? and payout_id = ? order by number
            """;

    static final String PAYOUTS_BLOCKED = """
            select blocked_reason, count(*) as total from payments.payouts where status = 'BLOCKED' group by 1
            """;

    static final String REFUNDS_BLOCKED = """
            select blocked_reason, count(*) as total from payments.refunds where status = 'BLOCKED' group by 1
            """;

    static final String PLATFORM_BLOCKED = """
            select blocked_reason, count(*) as total from payments.platform_payouts where status = 'BLOCKED' group by 1
            """;

    static final String PAYOUTS_STUCK = """
            select count(*) from payments.payouts o
            where o.status in ('SUBMITTING', 'SUBMITTED', 'UNKNOWN')
              and exists (select 1 from payments.payout_attempts a
                          where a.shop_id = o.shop_id and a.payout_id = o.id and a.status = 'OPEN' and a.created_at < ?)
            """;

    static final String REFUNDS_STUCK = """
            select count(*) from payments.refunds
            where status in ('SUBMITTING', 'SUBMITTED', 'UNKNOWN') and attempt_started_at < ?
            """;

    static final String PLATFORM_STUCK = """
            select count(*) from payments.platform_payouts o
            where o.status in ('SUBMITTING', 'SUBMITTED', 'UNKNOWN')
              and exists (select 1 from payments.platform_payout_attempts a
                          where a.payout_id = o.id and a.status = 'OPEN' and a.created_at < ?)
            """;

    static final String MISMATCHES = """
            select count(*) from payments.payments where status = 'AMOUNT_MISMATCH'
            """;

    static final String OPEN_RISK_CASES = """
            select count(*) from payments.risk_cases where status = 'OPEN'
            """;

    /** Filtres d'une liste : seules les valeurs viennent de la requête, jamais le texte SQL. */
    private static final class Where {

        private final List<String> conditions = new ArrayList<>();
        private final List<Object> values = new ArrayList<>();

        Where and(String condition, Object value) {
            if (value != null) {
                conditions.add(condition);
                values.add(value instanceof Enum<?> e ? e.name() : value);
            }
            return this;
        }
    }

    private record Slice<T>(List<T> items, boolean hasMore) {}

    private final JdbcTemplate jdbc;
    private final Reconciliation reconciliation;
    private final Clock clock;
    private final JsonMapper json;

    AdminPayments(JdbcTemplate jdbc, Reconciliation reconciliation, Clock clock, JsonMapper json) {
        this.jdbc = jdbc;
        this.reconciliation = reconciliation;
        this.clock = clock;
        this.json = json;
    }

    AdminSummary summary() {
        Instant now = clock.instant();
        Timestamp stuck = Timestamp.from(now.minus(reconciliation.stuckAfter()));
        return new AdminSummary(
                transfers(PAYOUTS_BLOCKED, PAYOUTS_STUCK, stuck),
                transfers(REFUNDS_BLOCKED, REFUNDS_STUCK, stuck),
                transfers(PLATFORM_BLOCKED, PLATFORM_STUCK, stuck),
                jdbc.queryForObject(MISMATCHES, Long.class),
                jdbc.queryForObject(
                        Reconciliation.ORPHANS, Long.class, Timestamp.from(now.minus(reconciliation.grace()))),
                jdbc.queryForObject(StatementStore.OPEN_COUNT, Long.class),
                jdbc.queryForObject(OPEN_RISK_CASES, Long.class),
                reconciliation.lastRunAt().orElse(null));
    }

    AdminAccountPage accounts(AccountStatus status, int limit, int offset) {
        var where = new Where().and("a.status = ?", status);
        var slice = page(
                ACCOUNTS,
                where,
                "a.updated_at desc, a.shop_id",
                limit,
                offset,
                (rs, row) -> new AdminAccount(
                        rs.getObject("shop_id", UUID.class),
                        rs.getString("country").strip(),
                        AccountStatus.valueOf(rs.getString("status")),
                        instant(rs, "updated_at")));
        return new AdminAccountPage(slice.items(), slice.hasMore(), limit, offset);
    }

    AdminTransactionPage transactions(
            UUID shopId,
            String orderNumber,
            PaymentStatus status,
            Purpose purpose,
            Instant from,
            Instant to,
            int limit,
            int offset) {
        var where = new Where()
                .and("p.shop_id = ?", shopId)
                .and("p.order_number = ?", orderNumber)
                .and("p.status = ?", status)
                .and("p.purpose = ?", purpose)
                .and("p.created_at >= ?", timestamp(from))
                .and("p.created_at < ?", timestamp(to));
        var slice = page(TRANSACTIONS, where, "p.created_at desc, p.id", limit, offset, AdminPayments::transaction);
        return new AdminTransactionPage(slice.items(), slice.hasMore(), limit, offset);
    }

    Optional<AdminTransactionDetail> detail(UUID shopId, UUID id) {
        return jdbc
                .query(TRANSACTIONS + "where p.shop_id = ? and p.id = ?", AdminPayments::payment, shopId, id)
                .stream()
                .findFirst()
                .map(payment -> new AdminTransactionDetail(
                        payment,
                        jdbc.query(JOURNAL, this::journalEntry, shopId, id),
                        payoutOf(shopId, id),
                        jdbc
                                .query(
                                        REFUNDS + "where r.shop_id = ? and r.payment_id = ?",
                                        AdminPayments::refund,
                                        shopId,
                                        id)
                                .stream()
                                .findFirst()
                                .orElse(null)));
    }

    AdminPayoutPage payouts(UUID shopId, PayoutStatus status, BlockedReason reason, int limit, int offset) {
        var where = new Where()
                .and("o.shop_id = ?", shopId)
                .and("o.status = ?", status)
                .and("o.blocked_reason = ?", reason);
        var slice = page(PAYOUTS, where, "o.created_at desc, o.id", limit, offset, AdminPayments::payout);
        return new AdminPayoutPage(slice.items(), slice.hasMore(), limit, offset);
    }

    AdminRefundPage refunds(UUID shopId, RefundStatus status, RefundBlockedReason reason, int limit, int offset) {
        var where = new Where()
                .and("r.shop_id = ?", shopId)
                .and("r.status = ?", status)
                .and("r.blocked_reason = ?", reason);
        var slice = page(REFUNDS, where, "r.created_at desc, r.id", limit, offset, AdminPayments::refund);
        return new AdminRefundPage(slice.items(), slice.hasMore(), limit, offset);
    }

    AdminPlatformPayoutPage platformPayouts(String country, PlatformPayoutStatus status, int limit, int offset) {
        var where = new Where().and("o.country = ?", country).and("o.status = ?", status);
        var slice =
                page(PLATFORM_PAYOUTS, where, "o.created_at desc, o.id", limit, offset, AdminPayments::platformPayout);
        return new AdminPlatformPayoutPage(slice.items(), slice.hasMore(), limit, offset);
    }

    /** Lit une ligne de plus que demandé pour savoir s'il en reste, sans compter le total. */
    private <T> Slice<T> page(String select, Where where, String order, int limit, int offset, RowMapper<T> mapper) {
        String sql = select
                + (where.conditions.isEmpty() ? "" : " where " + String.join(" and ", where.conditions))
                + " order by " + order + " limit ? offset ?";
        var values = new ArrayList<>(where.values);
        values.add(limit + 1);
        values.add(offset);
        List<T> rows = jdbc.query(sql, mapper, values.toArray());
        boolean hasMore = rows.size() > limit;
        return new Slice<>(hasMore ? rows.subList(0, limit) : rows, hasMore);
    }

    private AdminTransferSummary transfers(String blockedSql, String stuckSql, Timestamp stuckBefore) {
        Map<String, Long> blocked = new LinkedHashMap<>();
        jdbc.query(blockedSql, rs -> {
            blocked.put(rs.getString("blocked_reason"), rs.getLong("total"));
        });
        return new AdminTransferSummary(blocked, jdbc.queryForObject(stuckSql, Long.class, stuckBefore));
    }

    private AdminPayoutDetail payoutOf(UUID shopId, UUID paymentId) {
        return jdbc
                .query(PAYOUTS + "where o.shop_id = ? and o.payment_id = ?", AdminPayments::payout, shopId, paymentId)
                .stream()
                .findFirst()
                .map(payout -> new AdminPayoutDetail(
                        payout, jdbc.query(ATTEMPTS, AdminPayments::attempt, shopId, payout.id())))
                .orElse(null);
    }

    private AdminJournalEntry journalEntry(ResultSet rs, int row) throws SQLException {
        return new AdminJournalEntry(
                rs.getString("type"),
                json.readValue(rs.getString("detail"), new TypeReference<Map<String, Object>>() {}),
                instant(rs, "at"));
    }

    private static AdminTransaction transaction(ResultSet rs, int row) throws SQLException {
        return new AdminTransaction(
                rs.getObject("id", UUID.class),
                rs.getObject("shop_id", UUID.class),
                rs.getString("shop_name"),
                Purpose.valueOf(rs.getString("purpose")),
                rs.getObject("order_id", UUID.class),
                rs.getString("order_number"),
                rs.getInt("attempt"),
                PaymentStatus.valueOf(rs.getString("status")),
                rs.getString("currency"),
                rs.getLong("merchant_amount"),
                rs.getLong("gross_amount"),
                rs.getObject("paid_amount", Long.class),
                rs.getString("reference"),
                instant(rs, "created_at"));
    }

    private static AdminPayment payment(ResultSet rs, int row) throws SQLException {
        return new AdminPayment(
                transaction(rs, row),
                rs.getLong("fee_amount"),
                rs.getObject("provider_fee_amount", Long.class),
                rs.getString("provider_request_id"),
                rs.getString("provider_transaction_id"),
                rs.getString("payer_number_masked"),
                rs.getString("platform_country"),
                rs.getString("failure_reason"),
                rs.getBoolean("late"),
                instant(rs, "deadline_at"),
                instant(rs, "requested_at"),
                instant(rs, "last_checked_at"));
    }

    private static AdminPayout payout(ResultSet rs, int row) throws SQLException {
        String reason = rs.getString("blocked_reason");
        return new AdminPayout(
                rs.getObject("id", UUID.class),
                rs.getObject("shop_id", UUID.class),
                rs.getString("shop_name"),
                rs.getObject("payment_id", UUID.class),
                rs.getString("order_number"),
                rs.getLong("amount"),
                rs.getString("currency"),
                PayoutStatus.valueOf(rs.getString("status")),
                reason == null ? null : BlockedReason.valueOf(reason),
                rs.getInt("attempt_count"),
                rs.getString("reference"),
                rs.getString("provider_transfer_id"),
                instant(rs, "created_at"),
                instant(rs, "paid_at"));
    }

    private static AdminRefund refund(ResultSet rs, int row) throws SQLException {
        String reason = rs.getString("blocked_reason");
        Date declaredOn = rs.getDate("declared_on");
        return new AdminRefund(
                rs.getObject("id", UUID.class),
                rs.getObject("shop_id", UUID.class),
                rs.getString("shop_name"),
                rs.getObject("payment_id", UUID.class),
                rs.getString("order_number"),
                rs.getLong("amount"),
                rs.getString("currency"),
                RefundMode.valueOf(rs.getString("mode")),
                RefundCause.valueOf(rs.getString("cause")),
                RefundStatus.valueOf(rs.getString("status")),
                reason == null ? null : RefundBlockedReason.valueOf(reason),
                rs.getInt("attempt_count"),
                rs.getString("reference"),
                rs.getString("provider_transfer_id"),
                declaredOn == null ? null : declaredOn.toLocalDate(),
                instant(rs, "created_at"),
                instant(rs, "completed_at"));
    }

    private static AdminPlatformPayout platformPayout(ResultSet rs, int row) throws SQLException {
        String reason = rs.getString("blocked_reason");
        return new AdminPlatformPayout(
                rs.getObject("id", UUID.class),
                rs.getString("country"),
                rs.getObject("business_day", LocalDate.class),
                rs.getInt("chunk"),
                rs.getLong("amount"),
                rs.getString("currency"),
                PlatformPayoutStatus.valueOf(rs.getString("status")),
                reason == null ? null : PlatformBlockedReason.valueOf(reason),
                rs.getInt("attempt_count"),
                rs.getString("reference"),
                rs.getString("provider_transfer_id"),
                instant(rs, "created_at"),
                instant(rs, "paid_at"));
    }

    private static AdminTransferAttempt attempt(ResultSet rs, int row) throws SQLException {
        return new AdminTransferAttempt(
                rs.getInt("number"),
                rs.getString("reference"),
                rs.getLong("amount"),
                rs.getString("status"),
                rs.getBoolean("maybe_sent"),
                rs.getString("provider_transfer_id"),
                rs.getString("error_code"),
                instant(rs, "created_at"));
    }

    private static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
