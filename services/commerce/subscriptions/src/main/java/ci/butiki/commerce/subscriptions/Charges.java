package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.tenancy.Ids;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Échéances d'une boutique (sous Row-Level Security : à lire et écrire dans la boutique concernée). */
@Repository
class Charges {

    /** Échéance ouverte, en attente de paiement. */
    record Open(
            UUID id,
            Instant periodStart,
            Instant periodEnd,
            long merchantAmount,
            long feeAmount,
            long grossAmount,
            String currency,
            String planCode,
            int collectionRateBps,
            int payoutRateBps) {}

    /** Une échéance, quel que soit son état. */
    record Charge(
            UUID id,
            String status,
            Instant periodStart,
            Instant periodEnd,
            long merchantAmount,
            long feeAmount,
            long grossAmount,
            String currency,
            String planCode,
            UUID paymentId,
            Instant paidAt) {}

    private static final String CHARGE_COLUMNS = """
            id, status, period_start, period_end, merchant_amount, fee_amount, gross_amount, currency, plan_code,
            payment_id, paid_at""";

    private final JdbcTemplate jdbc;

    Charges(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Open> open(UUID shopId) {
        return jdbc
                .query(
                        """
                        select id, period_start, period_end, merchant_amount, fee_amount, gross_amount, currency, plan_code,
                               collection_rate_bps, payout_rate_bps
                        from subscriptions.charges where shop_id = ? and status = 'OPEN'
                        """,
                        (rs, row) -> new Open(
                                rs.getObject("id", UUID.class),
                                rs.getTimestamp("period_start").toInstant(),
                                rs.getTimestamp("period_end").toInstant(),
                                rs.getLong("merchant_amount"),
                                rs.getLong("fee_amount"),
                                rs.getLong("gross_amount"),
                                rs.getString("currency"),
                                rs.getString("plan_code"),
                                rs.getInt("collection_rate_bps"),
                                rs.getInt("payout_rate_bps")),
                        shopId)
                .stream()
                .findFirst();
    }

    Optional<Charge> find(UUID shopId, UUID id) {
        return jdbc
                .query(
                        "select " + CHARGE_COLUMNS + " from subscriptions.charges where shop_id = ? and id = ?",
                        Charges::charge,
                        shopId,
                        id)
                .stream()
                .findFirst();
    }

    /** La plus récente, ouverte, payée ou annulée. */
    Optional<Charge> latest(UUID shopId) {
        return jdbc
                .query(
                        "select " + CHARGE_COLUMNS
                                + " from subscriptions.charges where shop_id = ? order by created_at desc, id desc limit 1",
                        Charges::charge,
                        shopId)
                .stream()
                .findFirst();
    }

    private static Charge charge(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        Timestamp paidAt = rs.getTimestamp("paid_at");
        return new Charge(
                rs.getObject("id", UUID.class),
                rs.getString("status"),
                rs.getTimestamp("period_start").toInstant(),
                rs.getTimestamp("period_end").toInstant(),
                rs.getLong("merchant_amount"),
                rs.getLong("fee_amount"),
                rs.getLong("gross_amount"),
                rs.getString("currency"),
                rs.getString("plan_code"),
                rs.getObject("payment_id", UUID.class),
                paidAt == null ? null : paidAt.toInstant());
    }

    /** Échéance en attente de paiement en ligne, avec le prix, les frais et les taux appliqués. */
    UUID insertOpen(
            UUID shopId,
            String planCode,
            Instant periodStart,
            Instant periodEnd,
            boolean first,
            String currency,
            long merchantAmount,
            long feeAmount,
            int collectionRateBps,
            int payoutRateBps) {
        UUID id = Ids.next();
        jdbc.update(
                """
                insert into subscriptions.charges
                    (shop_id, id, plan_code, period_start, period_end, kind, method, merchant_amount, fee_amount,
                     gross_amount, currency, collection_rate_bps, payout_rate_bps, status)
                values (?, ?, ?, ?, ?, ?, 'ONLINE', ?, ?, ?, ?, ?, ?, 'OPEN')
                """,
                shopId,
                id,
                planCode,
                Timestamp.from(periodStart),
                Timestamp.from(periodEnd),
                first ? "FIRST" : "RENEWAL",
                merchantAmount,
                feeAmount,
                merchantAmount + feeAmount,
                currency,
                collectionRateBps,
                payoutRateBps);
        return id;
    }

    void cancel(UUID shopId, UUID id) {
        jdbc.update(
                "update subscriptions.charges set status = 'CANCELLED', version = version + 1"
                        + " where shop_id = ? and id = ? and status = 'OPEN'",
                shopId,
                id);
    }

    /**
     * Paiement en ligne constaté. La période définitive est celle que calcule l'abonnement au paiement : elle remplace
     * la période estimée à l'ouverture.
     */
    void markPaid(
            UUID shopId,
            UUID id,
            boolean first,
            Instant periodStart,
            Instant periodEnd,
            UUID paymentId,
            Instant paidAt,
            boolean late) {
        jdbc.update(
                """
                update subscriptions.charges
                set status = 'PAID', kind = ?, period_start = ?, period_end = ?, payment_id = ?, paid_at = ?,
                    late = ?, version = version + 1
                where shop_id = ? and id = ?
                """,
                first ? "FIRST" : "RENEWAL",
                Timestamp.from(periodStart),
                Timestamp.from(periodEnd),
                paymentId,
                Timestamp.from(paidAt),
                late,
                shopId,
                id);
    }

    boolean hasPaid(UUID shopId) {
        Boolean paid = jdbc.queryForObject(
                "select exists (select 1 from subscriptions.charges where shop_id = ? and status = 'PAID')",
                Boolean.class,
                shopId);
        return Boolean.TRUE.equals(paid);
    }

    /** Période payée hors ligne et enregistrée par l'équipe : payée tout de suite, sans frais de paiement. */
    UUID insertManualPaid(
            UUID shopId,
            String planCode,
            Instant periodStart,
            Instant periodEnd,
            boolean first,
            long amount,
            String currency,
            Instant paidAt,
            String note) {
        UUID id = Ids.next();
        jdbc.update(
                """
                insert into subscriptions.charges
                    (shop_id, id, plan_code, period_start, period_end, kind, method, merchant_amount, fee_amount,
                     gross_amount, currency, status, paid_at, note)
                values (?, ?, ?, ?, ?, ?, 'MANUAL', ?, 0, ?, ?, 'PAID', ?, ?)
                """,
                shopId,
                id,
                planCode,
                Timestamp.from(periodStart),
                Timestamp.from(periodEnd),
                first ? "FIRST" : "RENEWAL",
                amount,
                amount,
                currency,
                Timestamp.from(paidAt),
                note);
        return id;
    }
}
