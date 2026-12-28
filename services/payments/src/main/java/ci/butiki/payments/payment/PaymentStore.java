package ci.butiki.payments.payment;

import ci.butiki.payments.secrets.EncryptedSecret;
import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Accès aux paiements. Chaque requête filtre sur {@code shop_id}, sauf les tâches déclarées (test
 * {@code PaymentStoreTest}).
 *
 * <p>Avant un appel à Jèko, la ligne est réservée ({@code claim…}) : le poller, le statut public et le webhook peuvent
 * arriver ensemble. Chaque changement de statut écrit, dans la même transaction, une ligne du journal et l'événement
 * éventuel.
 */
@Repository
class PaymentStore {

    static final String CONFIRMED = "payments.payment.confirmed";
    static final String FAILED = "payments.payment.failed";

    static final String INSERT = """
            insert into payments.payments
                (shop_id, id, purpose, platform_country, order_id, order_number, attempt, method, currency,
                 merchant_amount, fee_amount, gross_amount, collection_rate_bps, payout_rate_bps, shop_host, reference,
                 status, deadline_at, expires_at, next_check_at)
            values (?, ?, ?, ?, ?, ?, ?, 'WAVE', ?, ?, ?, ?, ?, ?, ?, ?, 'CREATED', ?, ?, ?)
            on conflict do nothing
            """;

    /** Le lien signé ne porte que la commande : il ouvre l'accès à sa boutique. */
    static final String LATEST_OF_ORDER = """
            select * from payments.payments where order_id = ? order by attempt desc limit 1
            """;

    static final String NOTIFIED = """
            select * from payments.payments where shop_id = ? and (reference = ? or provider_request_id = ?)
            """;

    /** Webhook du compte de Butiki : aucune boutique n'y figure, la référence (unique) désigne le paiement. */
    static final String NOTIFIED_PLATFORM = """
            select * from payments.payments
            where purpose = 'SUBSCRIPTION' and (reference = ? or provider_request_id = ?)
            """;

    static final String CLAIM = """
            update payments.payments set version = version + 1, locked_until = ?
            where shop_id = ? and id = ? and (locked_until is null or locked_until < ?)
            returning *
            """;

    static final String CLAIM_STALE = """
            update payments.payments set version = version + 1, locked_until = ?
            where shop_id = ? and id = ? and (locked_until is null or locked_until < ?)
              and status = 'REQUESTED' and last_checked_at < ?
            returning *
            """;

    /** Tâche transversale : le prochain paiement à traiter, toutes boutiques confondues. */
    static final String CLAIM_DUE = """
            update payments.payments set version = version + 1, locked_until = ?
            where (shop_id, id) in (
                select shop_id, id from payments.payments
                where next_check_at <= ? and (locked_until is null or locked_until < ?)
                order by next_check_at limit 1
                for update skip locked)
            returning *
            """;

    static final String RELEASE = """
            update payments.payments set locked_until = null where shop_id = ? and id = ? and version = ?
            """;

    static final String PREVIOUS = """
            select status from payments.payments where shop_id = ? and id = ? and version = ? for update
            """;

    static final String UPDATE = """
            update payments.payments set
                status = ?, provider_request_id = ?, redirect_url = ?, requested_at = ?, next_check_at = ?,
                last_checked_at = ?, check_count = ?, provider_transaction_id = ?, paid_amount = ?,
                provider_fee_amount = ?, payer_number_enc = ?, payer_number_hash = ?, payer_number_masked = ?,
                secret_key_version = ?, late = ?, failure_reason = ?
            where shop_id = ? and id = ? and version = ?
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

    /** Tâche transversale : effacement des numéros de payeur arrivés au terme de leur conservation. */
    static final String ERASE_PAYER_NUMBERS = """
            update payments.payments set payer_number_enc = null
            where payer_number_enc is not null and created_at < ?
            """;

    /** Tâche transversale : l'empreinte et le repère masqué du payeur partent à leur tour, le paiement reste. */
    static final String ANONYMIZE_PAYERS = """
            update payments.payments set payer_number_hash = null, payer_number_masked = null
            where (payer_number_hash is not null or payer_number_masked is not null) and created_at < ?
            """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final JsonMapper json;

    PaymentStore(JdbcTemplate jdbc, TransactionTemplate transactions, Clock clock, JsonMapper json) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.clock = clock;
        this.json = json;
    }

    /**
     * Ajoute un essai, à traiter tout de suite.
     *
     * @return faux si cet essai, ou un essai actif de la commande, existe déjà
     */
    boolean insert(Payment p) {
        return Boolean.TRUE.equals(transactions.execute(tx -> {
            int inserted = jdbc.update(
                    INSERT,
                    p.shopId,
                    p.id,
                    p.purpose.name(),
                    p.platformCountry,
                    p.orderId,
                    p.orderNumber,
                    p.attempt,
                    p.currency,
                    p.merchantAmount,
                    p.feeAmount,
                    p.grossAmount,
                    p.collectionRateBps,
                    p.payoutRateBps,
                    p.shopHost,
                    p.reference,
                    timestamp(p.deadlineAt),
                    timestamp(p.expiresAt),
                    timestamp(clock.instant()));
            if (inserted == 1) {
                journal(p, null);
            }
            return inserted == 1;
        }));
    }

    Optional<Payment> latestOfOrder(UUID orderId) {
        return jdbc.query(LATEST_OF_ORDER, this::read, orderId).stream().findFirst();
    }

    /** Le paiement d'une boutique désigné par un webhook. */
    Optional<Payment> findNotified(UUID shopId, String reference, String providerRequestId) {
        return jdbc.query(NOTIFIED, this::read, shopId, reference, providerRequestId).stream()
                .findFirst();
    }

    /** Le paiement d'abonnement désigné par un webhook du compte de Butiki. */
    Optional<Payment> findNotifiedPlatform(String reference, String providerRequestId) {
        return jdbc.query(NOTIFIED_PLATFORM, this::read, reference, providerRequestId).stream()
                .findFirst();
    }

    /** Vide si un autre traitement tient la ligne. */
    Optional<Payment> claim(UUID shopId, UUID id, Duration lease) {
        Instant now = clock.instant();
        return jdbc.query(CLAIM, this::read, timestamp(now.plus(lease)), shopId, id, timestamp(now)).stream()
                .findFirst();
    }

    /** Réserve un paiement ouvert dont la dernière lecture chez Jèko a plus de {@code staleAfter}. */
    Optional<Payment> claimStale(UUID shopId, UUID id, Duration lease, Duration staleAfter) {
        Instant now = clock.instant();
        return jdbc
                .query(
                        CLAIM_STALE,
                        this::read,
                        timestamp(now.plus(lease)),
                        shopId,
                        id,
                        timestamp(now),
                        timestamp(now.minus(staleAfter)))
                .stream()
                .findFirst();
    }

    Optional<Payment> claimDue(Duration lease) {
        Instant now = clock.instant();
        return jdbc.query(CLAIM_DUE, this::read, timestamp(now.plus(lease)), timestamp(now), timestamp(now)).stream()
                .findFirst();
    }

    void release(Payment p) {
        jdbc.update(RELEASE, p.shopId, p.id, p.version);
    }

    /** Enregistre le paiement réservé ; refusé si un autre traitement l'a repris entre-temps. */
    void save(Payment p) {
        transactions.executeWithoutResult(tx -> {
            PaymentStatus previous = jdbc
                    .query(
                            PREVIOUS,
                            (rs, row) -> PaymentStatus.valueOf(rs.getString("status")),
                            p.shopId,
                            p.id,
                            p.version)
                    .stream()
                    .findFirst()
                    .orElseThrow(
                            () -> new IllegalStateException("Paiement " + p.id + " repris par un autre traitement"));
            write(p);
            if (previous != p.status) {
                journal(p, previous);
                publish(p);
            }
        });
    }

    int erasePayerNumbers(Instant before) {
        return jdbc.update(ERASE_PAYER_NUMBERS, timestamp(before));
    }

    int anonymizePayers(Instant before) {
        return jdbc.update(ANONYMIZE_PAYERS, timestamp(before));
    }

    private void write(Payment p) {
        jdbc.update(
                UPDATE,
                p.status.name(),
                p.providerRequestId,
                p.redirectUrl == null ? null : p.redirectUrl.toString(),
                timestamp(p.requestedAt),
                timestamp(p.nextCheckAt),
                timestamp(p.lastCheckedAt),
                p.checkCount,
                p.providerTransactionId,
                p.paidAmount,
                p.providerFeeAmount,
                p.payerNumber == null ? null : p.payerNumber.data(),
                p.payerNumberHash,
                p.payerNumberMasked,
                p.payerNumber == null ? null : p.payerNumber.keyVersion(),
                p.late,
                p.failureReason,
                p.shopId,
                p.id,
                p.version);
    }

    private void journal(Payment p, PaymentStatus previous) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("attempt", p.attempt);
        if (previous != null) {
            detail.put("from", previous.name());
        }
        if (p.failureReason != null) {
            detail.put("reason", p.failureReason);
        }
        if (p.paidAmount != null) {
            detail.put("paidAmount", p.paidAmount);
            detail.put("providerFeeAmount", p.providerFeeAmount);
        }
        jdbc.update(INSERT_JOURNAL, p.shopId, p.id, p.status.name(), json.writeValueAsString(detail), p.shopId, p.id);
    }

    /** Seuls la réussite et l'échec intéressent les autres services. */
    private void publish(Payment p) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("paymentId", p.id.toString());
        data.put("orderId", p.orderId.toString());
        data.put("provider", "WAVE");
        data.put("purpose", p.purpose.name());
        String type;
        switch (p.status) {
            case SUCCEEDED -> {
                type = CONFIRMED;
                data.put("amount", p.merchantAmount);
                data.put("currency", p.currency);
                data.put("providerReference", p.providerTransactionId);
                data.put("grossAmount", p.grossAmount);
                data.put("late", p.late);
            }
            case FAILED, REQUEST_FAILED, EXPIRED -> {
                type = FAILED;
                data.put(
                        "reason",
                        switch (p.status) {
                            case FAILED -> "DECLINED";
                            case EXPIRED -> "EXPIRED";
                            default -> "PROVIDER_ERROR";
                        });
                data.put(
                        "retryable",
                        p.status.allowsNewAttempt() && clock.instant().isBefore(p.deadlineAt));
            }
            default -> {
                return;
            }
        }
        jdbc.update(
                INSERT_EVENT,
                p.shopId,
                UUID.randomUUID(),
                type,
                json.writeValueAsString(data),
                MDC.get("X-Correlation-Id"));
    }

    private Payment read(ResultSet rs, int row) throws SQLException {
        var p = new Payment(rs.getObject("shop_id", UUID.class), rs.getObject("id", UUID.class), rs.getLong("version"));
        p.purpose = Purpose.valueOf(rs.getString("purpose"));
        p.platformCountry = rs.getString("platform_country");
        p.orderId = rs.getObject("order_id", UUID.class);
        p.orderNumber = rs.getString("order_number");
        p.attempt = rs.getInt("attempt");
        p.currency = rs.getString("currency");
        p.merchantAmount = rs.getLong("merchant_amount");
        p.feeAmount = rs.getLong("fee_amount");
        p.grossAmount = rs.getLong("gross_amount");
        p.collectionRateBps = rs.getInt("collection_rate_bps");
        p.payoutRateBps = rs.getInt("payout_rate_bps");
        p.shopHost = rs.getString("shop_host");
        p.reference = rs.getString("reference");
        p.providerRequestId = rs.getString("provider_request_id");
        String redirect = rs.getString("redirect_url");
        p.redirectUrl = redirect == null ? null : URI.create(redirect);
        p.status = PaymentStatus.valueOf(rs.getString("status"));
        p.deadlineAt = instant(rs, "deadline_at");
        p.expiresAt = instant(rs, "expires_at");
        p.requestedAt = instant(rs, "requested_at");
        p.nextCheckAt = instant(rs, "next_check_at");
        p.lastCheckedAt = instant(rs, "last_checked_at");
        p.checkCount = rs.getInt("check_count");
        p.providerTransactionId = rs.getString("provider_transaction_id");
        p.paidAmount = rs.getObject("paid_amount", Long.class);
        p.providerFeeAmount = rs.getObject("provider_fee_amount", Long.class);
        byte[] payer = rs.getBytes("payer_number_enc");
        p.payerNumber = payer == null ? null : new EncryptedSecret(payer, rs.getInt("secret_key_version"));
        p.payerNumberHash = rs.getString("payer_number_hash");
        p.payerNumberMasked = rs.getString("payer_number_masked");
        p.late = rs.getBoolean("late");
        p.failureReason = rs.getString("failure_reason");
        return p;
    }

    private static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
