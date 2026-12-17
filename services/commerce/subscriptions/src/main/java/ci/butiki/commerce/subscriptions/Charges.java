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
            String currency) {}

    private final JdbcTemplate jdbc;

    Charges(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Open> open(UUID shopId) {
        return jdbc
                .query(
                        """
                        select id, period_start, period_end, merchant_amount, fee_amount, gross_amount, currency
                        from subscriptions.charges where shop_id = ? and status = 'OPEN'
                        """,
                        (rs, row) -> new Open(
                                rs.getObject("id", UUID.class),
                                rs.getTimestamp("period_start").toInstant(),
                                rs.getTimestamp("period_end").toInstant(),
                                rs.getLong("merchant_amount"),
                                rs.getLong("fee_amount"),
                                rs.getLong("gross_amount"),
                                rs.getString("currency")),
                        shopId)
                .stream()
                .findFirst();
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
