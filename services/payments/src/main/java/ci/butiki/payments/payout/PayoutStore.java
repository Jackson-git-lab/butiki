package ci.butiki.payments.payout;

import ci.butiki.payments.review.TakenOverException;
import ci.butiki.payments.review.TransferReview;
import ci.butiki.payments.review.TransferReviews;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Accès aux reversements. Chaque requête filtre sur {@code shop_id}, sauf les tâches déclarées (test
 * {@code PayoutStoreTest}).
 *
 * <p>Avant un appel à Jèko, la ligne est réservée ({@code claim…}). Chaque changement de statut écrit, dans la même
 * transaction, une ligne du journal du paiement et l'événement éventuel.
 */
@Repository
class PayoutStore {

    static final String COMPLETED = "payments.payout.completed";
    static final String BLOCKED = "payments.payout.blocked";

    private static final int LIST_LIMIT = 100;

    /**
     * Le paiement réussi d'une commande, celui que Commerce a retenu s'il le dit : la source du montant à reverser. Un
     * paiement dont le prix est rendu au payeur n'est plus à reverser ; un remboursement demandé par le commerçant mais
     * impossible depuis le magasin (sans numéro, ou reversement parti) ne retient rien.
     */
    static final String PAID_PAYMENT = """
            select id, merchant_amount, currency from payments.payments p
            where shop_id = ? and order_id = ? and purpose = 'ORDER' and (?::uuid is null or id = ?::uuid)
              and status = 'SUCCEEDED'
              and not exists (select 1 from payments.refunds r
                              where r.shop_id = p.shop_id and r.payment_id = p.id and r.mode = 'TRANSFER_FROM_STORE'
                                and not (r.cause = 'ORDER_REFUNDED' and r.status = 'BLOCKED'
                                    and r.blocked_reason in ('PAYER_NUMBER_UNAVAILABLE', 'PAYOUT_ALREADY_SENT')))
            order by attempt limit 1
            """;

    /** Un paiement réussi de la commande a un remboursement depuis le magasin. */
    static final String REFUNDED_PAYMENT = """
            select count(*) from payments.payments p
            where shop_id = ? and order_id = ? and (?::uuid is null or id = ?::uuid) and status = 'SUCCEEDED'
              and exists (select 1 from payments.refunds r
                          where r.shop_id = p.shop_id and r.payment_id = p.id and r.mode = 'TRANSFER_FROM_STORE')
            """;

    /**
     * Les paiements de la commande, comme pour un remboursement : reverser et rembourser la même commande ne peut pas se
     * croiser.
     */
    static final String LOCK_PAYMENTS = """
            select 1 from payments.payments
            where shop_id = ? and order_id = (select order_id from payments.payments where shop_id = ? and id = ?)
            order by id for update
            """;

    static final String INSERT = """
            insert into payments.payouts
                (shop_id, id, payment_id, order_id, order_number, amount, currency, status, next_attempt_at)
            select shop_id, ?, id, order_id, order_number, merchant_amount, currency, 'PENDING', ?
            from payments.payments p where shop_id = ? and id = ? and purpose = 'ORDER' and status = 'SUCCEEDED'
              and not exists (select 1 from payments.refunds r
                              where r.shop_id = p.shop_id and r.payment_id = p.id and r.mode = 'TRANSFER_FROM_STORE'
                                and not (r.cause = 'ORDER_REFUNDED' and r.status = 'BLOCKED'
                                    and r.blocked_reason in ('PAYER_NUMBER_UNAVAILABLE', 'PAYOUT_ALREADY_SENT')))
            on conflict do nothing
            """;

    static final String FIND = "select * from payments.payouts where shop_id = ? and id = ?";

    static final String LIST = """
            select * from payments.payouts where shop_id = ? order by created_at desc, id limit ?
            """;

    static final String NOTIFIED = """
            select payout_id from payments.payout_attempts
            where shop_id = ? and (reference = ? or provider_transfer_id = ?)
            """;

    static final String OPEN_ATTEMPT = """
            select * from payments.payout_attempts where shop_id = ? and payout_id = ? and status = 'OPEN'
            """;

    static final String FAILED_ATTEMPT = """
            select * from payments.payout_attempts
            where shop_id = ? and payout_id = ? and reference = ? and status = 'FAILED'
            """;

    static final String CLAIM = """
            update payments.payouts set version = version + 1, locked_until = ?
            where shop_id = ? and id = ? and (locked_until is null or locked_until < ?)
            returning *
            """;

    /** Tâche transversale : le prochain reversement à traiter, toutes boutiques confondues. */
    static final String CLAIM_DUE = """
            update payments.payouts set version = version + 1, locked_until = ?
            where (shop_id, id) in (
                select shop_id, id from payments.payouts
                where next_attempt_at <= ? and (locked_until is null or locked_until < ?)
                order by next_attempt_at limit 1
                for update skip locked)
            returning *
            """;

    static final String RELEASE = """
            update payments.payouts set locked_until = null where shop_id = ? and id = ? and version = ?
            """;

    static final String PREVIOUS = """
            select status from payments.payouts where shop_id = ? and id = ? and version = ? for update
            """;

    static final String UPDATE = """
            update payments.payouts set
                status = ?, blocked_reason = ?, attempt_count = ?, failure_count = ?, check_count = ?,
                next_attempt_at = ?, provider_fee_amount = ?, paid_at = ?
            where shop_id = ? and id = ? and version = ?
            """;

    /** Référence, destinataire et montant d'un essai ne sont jamais réécrits. */
    static final String SAVE_ATTEMPT = """
            insert into payments.payout_attempts
                (shop_id, payout_id, number, reference, contact_id, amount, status, maybe_sent,
                 provider_transfer_id, error_code, created_at, last_sent_at)
            values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            on conflict (shop_id, payout_id, number) do update set
                status = excluded.status, maybe_sent = excluded.maybe_sent,
                provider_transfer_id = excluded.provider_transfer_id, error_code = excluded.error_code,
                last_sent_at = excluded.last_sent_at
            """;

    /** Atomique : deux relances en même temps n'en font qu'une. */
    static final String RETRY = """
            update payments.payouts set
                status = 'PENDING', blocked_reason = null, failure_count = 0, check_count = 0,
                next_attempt_at = ?, locked_until = null, version = version + 1
            where shop_id = ? and id = ? and status = 'BLOCKED' and blocked_reason <> 'REVIEW_REQUIRED'
            returning *
            """;

    static final String INSERT_JOURNAL = """
            insert into payments.payment_events (shop_id, payment_id, position, type, detail)
            select ?, ?, coalesce(max(position), 0) + 1, ?, ?::jsonb
            from payments.payment_events where shop_id = ? and payment_id = ?
            """;

    static final String INSERT_EVENT = """
            insert into payments.outbox_events (shop_id, id, type, version, payload, correlation_id)
            values (?, ?, ?, 1, ?::jsonb, ?)
            """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final TransferReviews reviews;
    private final Clock clock;
    private final JsonMapper json;

    PayoutStore(
            JdbcTemplate jdbc,
            TransactionTemplate transactions,
            TransferReviews reviews,
            Clock clock,
            JsonMapper json) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.reviews = reviews;
        this.clock = clock;
        this.json = json;
    }

    record PaidPayment(UUID id, long amount, String currency) {}

    /** @param paymentId le paiement retenu par Commerce ; {@code null} : le premier essai réussi de la commande */
    Optional<PaidPayment> paidPayment(UUID shopId, UUID orderId, UUID paymentId) {
        return jdbc
                .query(
                        PAID_PAYMENT,
                        (rs, row) -> new PaidPayment(
                                rs.getObject("id", UUID.class),
                                rs.getLong("merchant_amount"),
                                rs.getString("currency")),
                        shopId,
                        orderId,
                        paymentId,
                        paymentId)
                .stream()
                .findFirst();
    }

    /** Vrai si un remboursement depuis le magasin explique qu'il n'y ait rien à reverser. */
    boolean refunded(UUID shopId, UUID orderId, UUID paymentId) {
        return jdbc.queryForObject(REFUNDED_PAYMENT, Integer.class, shopId, orderId, paymentId, paymentId) > 0;
    }

    /**
     * Prépare le reversement d'un paiement réussi, à traiter tout de suite.
     *
     * @return vide si ce paiement, ou sa commande, a déjà le sien
     */
    Optional<UUID> insert(UUID shopId, UUID paymentId) {
        UUID id = UUID.randomUUID();
        return transactions.execute(tx -> {
            jdbc.queryForList(LOCK_PAYMENTS, Integer.class, shopId, shopId, paymentId);
            if (jdbc.update(INSERT, id, timestamp(clock.instant()), shopId, paymentId) == 0) {
                return Optional.<UUID>empty();
            }
            journal(find(shopId, id).orElseThrow(), null);
            return Optional.of(id);
        });
    }

    Optional<Payout> find(UUID shopId, UUID id) {
        return jdbc.query(FIND, this::read, shopId, id).stream().findFirst();
    }

    List<Payout> list(UUID shopId) {
        return jdbc.query(LIST, this::read, shopId, LIST_LIMIT);
    }

    /** Le reversement désigné par un webhook. */
    Optional<UUID> findNotified(UUID shopId, String reference, String transferId) {
        return jdbc.queryForList(NOTIFIED, UUID.class, shopId, reference, transferId).stream()
                .findFirst();
    }

    /** L'essai de cette référence, s'il est connu comme échoué ou jamais parti. */
    Optional<PayoutAttempt> failedAttempt(UUID shopId, UUID payoutId, String reference) {
        return jdbc.query(FAILED_ATTEMPT, this::readAttempt, shopId, payoutId, reference).stream()
                .findFirst();
    }

    /** Vide si un autre traitement tient la ligne. */
    Optional<Payout> claim(UUID shopId, UUID id, Duration lease) {
        Instant now = clock.instant();
        return jdbc.query(CLAIM, this::read, timestamp(now.plus(lease)), shopId, id, timestamp(now)).stream()
                .findFirst()
                .map(this::withAttempt);
    }

    Optional<Payout> claimDue(Duration lease) {
        Instant now = clock.instant();
        return jdbc.query(CLAIM_DUE, this::read, timestamp(now.plus(lease)), timestamp(now), timestamp(now)).stream()
                .findFirst()
                .map(this::withAttempt);
    }

    void release(Payout p) {
        jdbc.update(RELEASE, p.shopId, p.id, p.version);
    }

    /** Enregistre le reversement réservé ; refusé si un autre traitement l'a repris entre-temps. */
    void save(Payout p) {
        transactions.executeWithoutResult(tx -> {
            PayoutStatus previous = jdbc
                    .query(
                            PREVIOUS,
                            (rs, row) -> PayoutStatus.valueOf(rs.getString("status")),
                            p.shopId,
                            p.id,
                            p.version)
                    .stream()
                    .findFirst()
                    .orElseThrow(() -> new TakenOverException("Reversement " + p.id));
            jdbc.update(
                    UPDATE,
                    p.status.name(),
                    p.blockedReason == null ? null : p.blockedReason.name(),
                    p.attemptCount,
                    p.failureCount,
                    p.checkCount,
                    timestamp(p.nextAttemptAt),
                    p.providerFeeAmount,
                    timestamp(p.paidAt),
                    p.shopId,
                    p.id,
                    p.version);
            if (p.attempt != null) {
                saveAttempt(p, p.attempt);
            }
            if (previous != p.status) {
                journal(p, previous);
                publish(p);
            }
        });
    }

    /** Enregistre l'effet d'une décision de l'équipe et sa trace, ensemble ou pas du tout. */
    void saveReviewed(Payout p, TransferReview review) {
        transactions.executeWithoutResult(tx -> {
            save(p);
            // Toujours bloqué, mais le commerçant peut maintenant relancer : save ne voit pas ce changement.
            if (p.status == PayoutStatus.BLOCKED && p.blockedReason != BlockedReason.REVIEW_REQUIRED) {
                journal(p, PayoutStatus.BLOCKED, "PAYOUT_REVIEWED");
                publish(p);
            }
            reviews.record(review);
        });
    }

    /**
     * Rend au reversement un essai écarté à tort.
     *
     * @param dropped essai ouvert depuis, sûrement pas parti, ou {@code null}
     */
    void reattach(Payout p, PayoutAttempt dropped) {
        transactions.executeWithoutResult(tx -> {
            if (dropped != null) {
                saveAttempt(p, dropped);
            }
            save(p);
        });
    }

    /** Remet un reversement bloqué dans la file ; vide s'il ne peut pas être relancé. */
    Optional<Payout> retry(UUID shopId, UUID id) {
        return transactions.execute(tx -> {
            Optional<Payout> retried = jdbc.query(RETRY, this::read, timestamp(clock.instant()), shopId, id).stream()
                    .findFirst();
            retried.ifPresent(p -> journal(p, PayoutStatus.BLOCKED));
            return retried;
        });
    }

    private void saveAttempt(Payout p, PayoutAttempt a) {
        jdbc.update(
                SAVE_ATTEMPT,
                p.shopId,
                p.id,
                a.number,
                a.reference,
                a.contactId,
                a.amount,
                a.status.name(),
                a.maybeSent,
                a.providerTransferId,
                a.errorCode,
                timestamp(a.createdAt),
                timestamp(a.lastSentAt));
    }

    private Payout withAttempt(Payout p) {
        p.attempt = jdbc.query(OPEN_ATTEMPT, this::readAttempt, p.shopId, p.id).stream()
                .findFirst()
                .orElse(null);
        return p;
    }

    private void journal(Payout p, PayoutStatus previous) {
        journal(p, previous, "PAYOUT_" + p.status.name());
    }

    private void journal(Payout p, PayoutStatus previous, String type) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("payoutId", p.id.toString());
        detail.put("attempt", p.attemptCount);
        if (previous != null) {
            detail.put("from", previous.name());
        }
        if (p.blockedReason != null) {
            detail.put("reason", p.blockedReason.name());
        }
        if (p.attempt != null) {
            detail.put("reference", p.attempt.reference);
            if (p.attempt.errorCode != null) {
                detail.put("errorCode", p.attempt.errorCode);
            }
        }
        jdbc.update(
                INSERT_JOURNAL, p.shopId, p.paymentId, type, json.writeValueAsString(detail), p.shopId, p.paymentId);
    }

    /** Seuls le reversement fait et le blocage intéressent les autres services. */
    private void publish(Payout p) {
        String type = switch (p.status) {
            case PAID_OUT -> COMPLETED;
            case BLOCKED -> BLOCKED;
            default -> null;
        };
        if (type == null) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("payoutId", p.id.toString());
        data.put("paymentId", p.paymentId.toString());
        data.put("orderId", p.orderId.toString());
        data.put("orderNumber", p.orderNumber);
        data.put("amount", p.amount);
        data.put("currency", p.currency);
        if (p.status == PayoutStatus.BLOCKED) {
            data.put("reason", p.blockedReason.name());
        }
        jdbc.update(
                INSERT_EVENT,
                p.shopId,
                UUID.randomUUID(),
                type,
                json.writeValueAsString(data),
                MDC.get("X-Correlation-Id"));
    }

    private Payout read(ResultSet rs, int row) throws SQLException {
        var p = new Payout(rs.getObject("shop_id", UUID.class), rs.getObject("id", UUID.class), rs.getLong("version"));
        p.paymentId = rs.getObject("payment_id", UUID.class);
        p.orderId = rs.getObject("order_id", UUID.class);
        p.orderNumber = rs.getString("order_number");
        p.amount = rs.getLong("amount");
        p.currency = rs.getString("currency");
        p.status = PayoutStatus.valueOf(rs.getString("status"));
        String reason = rs.getString("blocked_reason");
        p.blockedReason = reason == null ? null : BlockedReason.valueOf(reason);
        p.attemptCount = rs.getInt("attempt_count");
        p.failureCount = rs.getInt("failure_count");
        p.checkCount = rs.getInt("check_count");
        p.nextAttemptAt = instant(rs, "next_attempt_at");
        p.providerFeeAmount = rs.getObject("provider_fee_amount", Long.class);
        p.paidAt = instant(rs, "paid_at");
        p.createdAt = instant(rs, "created_at");
        return p;
    }

    private PayoutAttempt readAttempt(ResultSet rs, int row) throws SQLException {
        var attempt = new PayoutAttempt(
                rs.getInt("number"),
                rs.getString("reference"),
                rs.getString("contact_id"),
                rs.getLong("amount"),
                instant(rs, "created_at"));
        attempt.status = PayoutAttempt.Status.valueOf(rs.getString("status"));
        attempt.maybeSent = rs.getBoolean("maybe_sent");
        attempt.providerTransferId = rs.getString("provider_transfer_id");
        attempt.errorCode = rs.getString("error_code");
        attempt.lastSentAt = instant(rs, "last_sent_at");
        return attempt;
    }

    private static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
