package ci.butiki.payments.refund;

import ci.butiki.payments.review.TakenOverException;
import ci.butiki.payments.review.TransferReview;
import ci.butiki.payments.review.TransferReviews;
import ci.butiki.payments.secrets.EncryptedSecret;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Accès aux remboursements. Chaque requête filtre sur {@code shop_id}, sauf les tâches déclarées (test
 * {@code RefundStoreTest}).
 *
 * <p>Ouvrir un remboursement verrouille d'abord les paiements de la commande : c'est ce verrou, pris aussi par la
 * création du reversement, qui empêche de rendre au client l'argent qu'on a déjà reversé au commerçant, et inversement.
 */
@Repository
class RefundStore {

    private static final Logger LOG = LoggerFactory.getLogger(RefundStore.class);

    private static final int LIST_LIMIT = 100;

    static final String LOCK_ORDER = """
            select 1 from payments.payments where shop_id = ? and order_id = ? order by id for update
            """;

    /** Le paiement réussi de la commande, verrouillé : la source du prix à rendre et du numéro du payeur. */
    static final String LOCK_PAYMENT = """
            select order_number, merchant_amount, currency, payer_number_enc is not null as payer_known
            from payments.payments
            where shop_id = ? and id = ? and order_id = ? and status = 'SUCCEEDED'
            for update
            """;

    static final String EXISTING = "select id from payments.refunds where shop_id = ? and payment_id = ?";

    /** Une commande n'a qu'un reversement, qui peut porter sur un autre de ses paiements. */
    static final String PAYOUT = """
            select id, payment_id, status from payments.payouts where shop_id = ? and order_id = ? for update
            """;

    /**
     * Un transfert bloqué que le commerçant a fait lui-même devient une déclaration, s'il est sûr que rien n'est parti.
     */
    static final String DECLARE_BLOCKED = """
            update payments.refunds set mode = 'DECLARED_BY_MERCHANT', status = 'DECLARED', blocked_reason = null,
                amount = ?, declared_on = ?, completed_at = ?, next_attempt_at = null, locked_until = null,
                version = version + 1
            where shop_id = ? and payment_id = ? and mode = 'TRANSFER_FROM_STORE' and status = 'BLOCKED'
              and reference is null and not maybe_sent
            returning *
            """;

    /**
     * Annule un reversement qui n'est sûrement pas parti. Le numéro de prise en charge change : un traitement qui
     * l'avait réservé ne peut plus l'enregistrer, donc plus rien envoyer.
     */
    static final String CANCEL_PAYOUT = """
            update payments.payouts p set status = 'CANCELLED', blocked_reason = null, next_attempt_at = null,
                locked_until = null, version = version + 1
            where shop_id = ? and id = ?
              and (status in ('PENDING', 'HOLD') or (status = 'BLOCKED' and blocked_reason <> 'REVIEW_REQUIRED'))
              and not exists (select 1 from payments.payout_attempts a
                              where a.shop_id = p.shop_id and a.payout_id = p.id and a.status = 'OPEN' and a.maybe_sent)
            """;

    /**
     * Le commerçant a remboursé de sa poche : le reversement annulé pour le transfert lui revient, au prix entier, quel
     * que soit le montant déclaré. Comme pour l'annulation, il peut porter sur un autre paiement de la commande ; jamais
     * sur un paiement rendu au payeur depuis le magasin.
     */
    static final String REOPEN_PAYOUT = """
            update payments.payouts p set status = 'PENDING', blocked_reason = null, next_attempt_at = ?,
                locked_until = null, version = version + 1
            where shop_id = ? and order_id = ? and status = 'CANCELLED'
              and not exists (select 1 from payments.refunds r
                              where r.shop_id = p.shop_id and r.payment_id = p.payment_id
                                and r.mode = 'TRANSFER_FROM_STORE')
            returning id, payment_id
            """;

    /** Le montant ne dépasse jamais le prix du paiement. */
    static final String INSERT = """
            insert into payments.refunds
                (shop_id, id, payment_id, order_id, order_number, amount, currency, mode, cause, status,
                 blocked_reason, declared_on, next_attempt_at, completed_at)
            select shop_id, ?::uuid, id, order_id, order_number, ?::bigint, currency, ?::text, ?::text, ?::text, ?::text,
                   ?::date, ?::timestamptz, ?::timestamptz
            from payments.payments
            where shop_id = ? and id = ? and purpose = 'ORDER' and status = 'SUCCEEDED'
              and merchant_amount >= ?::bigint
            on conflict do nothing
            """;

    static final String FIND = "select * from payments.refunds where shop_id = ? and id = ?";

    static final String LIST = """
            select * from payments.refunds where shop_id = ? order by created_at desc, id limit ?
            """;

    static final String NOTIFIED = """
            select id from payments.refunds where shop_id = ? and (reference = ? or provider_transfer_id = ?)
            """;

    static final String PAYER_NUMBER = """
            select payer_number_enc, secret_key_version from payments.payments
            where shop_id = ? and id = ? and payer_number_enc is not null
            """;

    static final String CLAIM = """
            update payments.refunds set version = version + 1, locked_until = ?
            where shop_id = ? and id = ? and (locked_until is null or locked_until < ?)
            returning *
            """;

    /** Tâche transversale : le prochain remboursement à traiter, toutes boutiques confondues. */
    static final String CLAIM_DUE = """
            update payments.refunds set version = version + 1, locked_until = ?
            where (shop_id, id) in (
                select shop_id, id from payments.refunds
                where next_attempt_at <= ? and (locked_until is null or locked_until < ?)
                order by next_attempt_at limit 1
                for update skip locked)
            returning *
            """;

    static final String RELEASE = """
            update payments.refunds set locked_until = null where shop_id = ? and id = ? and version = ?
            """;

    static final String PREVIOUS = """
            select status from payments.refunds where shop_id = ? and id = ? and version = ? for update
            """;

    static final String UPDATE = """
            update payments.refunds set
                status = ?, blocked_reason = ?, reference = ?, attempt_started_at = ?, contact_id = ?,
                maybe_sent = ?, provider_transfer_id = ?, provider_fee_amount = ?, attempt_count = ?,
                failure_count = ?, check_count = ?, next_attempt_at = ?, completed_at = ?,
                last_sent_at = ?
            where shop_id = ? and id = ? and version = ?
            """;

    /** Atomique : deux relances en même temps n'en font qu'une. Sans essai ouvert, rien n'est peut-être parti. */
    static final String RETRY = """
            update payments.refunds set
                status = 'PENDING', blocked_reason = null, failure_count = 0, check_count = 0,
                next_attempt_at = ?, locked_until = null, version = version + 1
            where shop_id = ? and id = ? and status = 'BLOCKED' and mode = 'TRANSFER_FROM_STORE'
              and reference is null
              and blocked_reason in ('ACCOUNT_NOT_READY', 'INSUFFICIENT_BALANCE', 'TRANSFER_REFUSED', 'FAILED_TOO_OFTEN')
            returning *
            """;

    static final String INSERT_JOURNAL = """
            insert into payments.payment_events (shop_id, payment_id, position, type, detail)
            select ?, ?, coalesce(max(position), 0) + 1, ?, ?::jsonb
            from payments.payment_events where shop_id = ? and payment_id = ?
            """;

    static final String COMPLETED_EVENT = "payments.refund.completed";
    static final String BLOCKED_EVENT = "payments.refund.blocked";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final TransferReviews reviews;
    private final Clock clock;
    private final JsonMapper json;

    RefundStore(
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

    /**
     * Ouvre le remboursement par transfert d'un paiement réussi, au prix payé. Si le commerçant rembourse la commande,
     * son reversement, s'il n'est pas parti, est annulé dans la même transaction. Un paiement refusé par Commerce ne
     * touche pas au reversement d'un autre paiement. Sans effet si le paiement a déjà son remboursement.
     *
     * @return l'identifiant du remboursement à envoyer tout de suite ; vide si rien n'est à envoyer (déjà fait, ou
     *     remboursement bloqué dès l'ouverture)
     * @throws IllegalArgumentException paiement réussi inconnu pour cette commande, prix et devise différents, ou
     *     paiement refusé qui porte pourtant le reversement
     */
    Optional<UUID> openTransfer(
            UUID shopId, UUID paymentId, UUID orderId, RefundCause cause, long expectedAmount, String currency) {
        return transactions.execute(tx -> {
            LockedPayment locked = lock(shopId, paymentId, orderId);
            if (locked.amount() != expectedAmount || !locked.currency().equals(currency)) {
                throw new IllegalArgumentException("Montant différent du paiement " + paymentId);
            }
            if (exists(shopId, paymentId)) {
                return Optional.<UUID>empty();
            }
            Optional<OrderPayout> payout = payout(shopId, orderId).filter(found -> !"CANCELLED".equals(found.status()));
            if (cause == RefundCause.PAYMENT_DECLINED
                    && payout.filter(found -> found.paymentId().equals(paymentId))
                            .isPresent()) {
                LOG.error("Paiement {} refusé par Commerce alors qu'il porte le reversement : à vérifier", paymentId);
                throw new IllegalArgumentException("Paiement refusé déjà retenu pour le reversement " + paymentId);
            }
            UUID id = UUID.randomUUID();
            RefundBlockedReason blocked = null;
            if (!locked.payerKnown()) {
                // Le reversement continue : sans numéro, le magasin ne peut rien rendre au payeur.
                blocked = RefundBlockedReason.PAYER_NUMBER_UNAVAILABLE;
            } else if (cause == RefundCause.ORDER_REFUNDED && payout.isPresent() && !cancel(shopId, payout.get())) {
                blocked = RefundBlockedReason.PAYOUT_ALREADY_SENT;
            }
            Instant now = clock.instant();
            jdbc.update(
                    INSERT,
                    id,
                    locked.amount(),
                    RefundMode.TRANSFER_FROM_STORE.name(),
                    cause.name(),
                    blocked == null ? RefundStatus.PENDING.name() : RefundStatus.BLOCKED.name(),
                    blocked == null ? null : blocked.name(),
                    null,
                    blocked == null ? timestamp(now) : null,
                    null,
                    shopId,
                    paymentId,
                    locked.amount());
            journal(find(shopId, id).orElseThrow(), null);
            if (blocked != null) {
                LOG.error("Remboursement {} bloqué dès l'ouverture : {}", id, blocked);
                publish(find(shopId, id).orElseThrow());
            }
            return blocked == null ? Optional.of(id) : Optional.<UUID>empty();
        });
    }

    /**
     * Garde la trace d'un remboursement fait par le commerçant, y compris à la place d'un transfert bloqué dont rien
     * n'est parti. Aucun argent ne bouge ici ; un reversement annulé pour ce transfert est rouvert dans la même
     * transaction, la tâche planifiée l'envoie.
     *
     * @return faux si le paiement a déjà son remboursement
     * @throws IllegalArgumentException paiement réussi inconnu pour cette commande, montant nul ou supérieur au prix
     *     payé, ou devise différente
     */
    boolean declare(UUID shopId, UUID paymentId, UUID orderId, long amount, String currency, LocalDate declaredOn) {
        return Boolean.TRUE.equals(transactions.execute(tx -> {
            LockedPayment locked = lock(shopId, paymentId, orderId);
            if (amount <= 0 || amount > locked.amount() || !locked.currency().equals(currency)) {
                throw new IllegalArgumentException("Montant incohérent avec le paiement " + paymentId);
            }
            if (exists(shopId, paymentId)) {
                Optional<Refund> declared = jdbc
                        .query(
                                DECLARE_BLOCKED,
                                this::read,
                                amount,
                                Date.valueOf(declaredOn),
                                timestamp(clock.instant()),
                                shopId,
                                paymentId)
                        .stream()
                        .findFirst();
                if (declared.isPresent()) {
                    journal(declared.get(), RefundStatus.BLOCKED);
                    // Un paiement refusé n'a jamais fait annuler de reversement.
                    if (declared.get().cause == RefundCause.ORDER_REFUNDED) {
                        reopenPayout(shopId, orderId);
                    }
                    return true;
                }
                jdbc.queryForList(EXISTING, UUID.class, shopId, paymentId).stream()
                        .map(id -> find(shopId, id).orElseThrow())
                        .filter(refund -> refund.mode == RefundMode.TRANSFER_FROM_STORE)
                        .forEach(refund -> LOG.error(
                                "Déclaration ignorée : le transfert du remboursement {} est en cours, parti ou incertain"
                                        + " ({}), le payeur risque d'être remboursé deux fois",
                                refund.id,
                                refund.status));
                return false;
            }
            UUID id = UUID.randomUUID();
            int inserted = jdbc.update(
                    INSERT,
                    id,
                    amount,
                    RefundMode.DECLARED_BY_MERCHANT.name(),
                    RefundCause.ORDER_REFUNDED.name(),
                    RefundStatus.DECLARED.name(),
                    null,
                    Date.valueOf(declaredOn),
                    null,
                    timestamp(clock.instant()),
                    shopId,
                    paymentId,
                    amount);
            if (inserted == 0) {
                return false;
            }
            journal(find(shopId, id).orElseThrow(), null);
            return true;
        }));
    }

    private record LockedPayment(long amount, String currency, boolean payerKnown) {}

    /** Verrouille les paiements de la commande et lit celui qui est réussi. */
    private LockedPayment lock(UUID shopId, UUID paymentId, UUID orderId) {
        jdbc.queryForList(LOCK_ORDER, Integer.class, shopId, orderId);
        return jdbc
                .query(
                        LOCK_PAYMENT,
                        (rs, row) -> new LockedPayment(
                                rs.getLong("merchant_amount"), rs.getString("currency"), rs.getBoolean("payer_known")),
                        shopId,
                        paymentId,
                        orderId)
                .stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Aucun paiement réussi " + paymentId + " pour la commande " + orderId));
    }

    private boolean exists(UUID shopId, UUID paymentId) {
        return !jdbc.queryForList(EXISTING, UUID.class, shopId, paymentId).isEmpty();
    }

    private void reopenPayout(UUID shopId, UUID orderId) {
        jdbc.queryForList(REOPEN_PAYOUT, timestamp(clock.instant()), shopId, orderId)
                .forEach(payout -> jdbc.update(
                        INSERT_JOURNAL,
                        shopId,
                        payout.get("payment_id"),
                        "PAYOUT_REOPENED",
                        json.writeValueAsString(
                                Map.of("payoutId", payout.get("id").toString(), "reason", "REFUND_DECLARED")),
                        shopId,
                        payout.get("payment_id")));
    }

    private record OrderPayout(UUID id, UUID paymentId, String status) {}

    private Optional<OrderPayout> payout(UUID shopId, UUID orderId) {
        return jdbc
                .query(
                        PAYOUT,
                        (rs, row) -> new OrderPayout(
                                rs.getObject("id", UUID.class),
                                rs.getObject("payment_id", UUID.class),
                                rs.getString("status")),
                        shopId,
                        orderId)
                .stream()
                .findFirst();
    }

    /** Faux si le reversement est parti ou peut l'être. */
    private boolean cancel(UUID shopId, OrderPayout payout) {
        if (jdbc.update(CANCEL_PAYOUT, shopId, payout.id()) == 0) {
            return false;
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("payoutId", payout.id().toString());
        detail.put("from", payout.status());
        detail.put("reason", "REFUND");
        jdbc.update(
                INSERT_JOURNAL,
                shopId,
                payout.paymentId(),
                "PAYOUT_CANCELLED",
                json.writeValueAsString(detail),
                shopId,
                payout.paymentId());
        return true;
    }

    Optional<Refund> find(UUID shopId, UUID id) {
        return jdbc.query(FIND, this::read, shopId, id).stream().findFirst();
    }

    List<Refund> list(UUID shopId) {
        return jdbc.query(LIST, this::read, shopId, LIST_LIMIT);
    }

    /** Le remboursement désigné par un webhook. */
    Optional<UUID> findNotified(UUID shopId, String reference, String transferId) {
        return jdbc.queryForList(NOTIFIED, UUID.class, shopId, reference, transferId).stream()
                .findFirst();
    }

    /** Numéro du payeur, chiffré, tant qu'il est gardé. */
    Optional<EncryptedSecret> payerNumber(UUID shopId, UUID paymentId) {
        return jdbc
                .query(
                        PAYER_NUMBER,
                        (rs, row) ->
                                new EncryptedSecret(rs.getBytes("payer_number_enc"), rs.getInt("secret_key_version")),
                        shopId,
                        paymentId)
                .stream()
                .findFirst();
    }

    /** Vide si un autre traitement tient la ligne. */
    Optional<Refund> claim(UUID shopId, UUID id, Duration lease) {
        Instant now = clock.instant();
        return jdbc.query(CLAIM, this::read, timestamp(now.plus(lease)), shopId, id, timestamp(now)).stream()
                .findFirst();
    }

    Optional<Refund> claimDue(Duration lease) {
        Instant now = clock.instant();
        return jdbc.query(CLAIM_DUE, this::read, timestamp(now.plus(lease)), timestamp(now), timestamp(now)).stream()
                .findFirst();
    }

    void release(Refund r) {
        jdbc.update(RELEASE, r.shopId, r.id, r.version);
    }

    /** Enregistre le remboursement réservé ; refusé si un autre traitement l'a repris entre-temps. */
    void save(Refund r) {
        transactions.executeWithoutResult(tx -> {
            RefundStatus previous = jdbc
                    .query(
                            PREVIOUS,
                            (rs, row) -> RefundStatus.valueOf(rs.getString("status")),
                            r.shopId,
                            r.id,
                            r.version)
                    .stream()
                    .findFirst()
                    .orElseThrow(() -> new TakenOverException("Remboursement " + r.id));
            jdbc.update(
                    UPDATE,
                    r.status.name(),
                    r.blockedReason == null ? null : r.blockedReason.name(),
                    r.reference,
                    timestamp(r.attemptStartedAt),
                    r.contactId,
                    r.maybeSent,
                    r.providerTransferId,
                    r.providerFeeAmount,
                    r.attemptCount,
                    r.failureCount,
                    r.checkCount,
                    timestamp(r.nextAttemptAt),
                    timestamp(r.completedAt),
                    timestamp(r.lastSentAt),
                    r.shopId,
                    r.id,
                    r.version);
            if (previous != r.status) {
                journal(r, previous);
                publish(r);
            }
        });
    }

    /** Enregistre l'effet d'une décision de l'équipe et sa trace, ensemble ou pas du tout. */
    void saveReviewed(Refund r, TransferReview review) {
        transactions.executeWithoutResult(tx -> {
            save(r);
            // Toujours bloqué, mais le propriétaire peut maintenant relancer : save ne voit pas ce changement.
            if (r.status == RefundStatus.BLOCKED && r.blockedReason != RefundBlockedReason.REVIEW_REQUIRED) {
                journal(r, RefundStatus.BLOCKED, "REFUND_REVIEWED", review.reference());
            }
            reviews.record(review);
        });
    }

    /** Remet un remboursement bloqué dans la file ; vide s'il ne peut pas être relancé. */
    Optional<Refund> retry(UUID shopId, UUID id) {
        return transactions.execute(tx -> {
            Optional<Refund> retried = jdbc.query(RETRY, this::read, timestamp(clock.instant()), shopId, id).stream()
                    .findFirst();
            retried.ifPresent(r -> journal(r, RefundStatus.BLOCKED));
            return retried;
        });
    }

    /** Seuls un transfert fait ou bloqué intéressent les autres services (le prix rendu, sans frais). */
    private void publish(Refund r) {
        if (r.mode != RefundMode.TRANSFER_FROM_STORE) {
            return;
        }
        String type = switch (r.status) {
            case COMPLETED -> COMPLETED_EVENT;
            case BLOCKED -> BLOCKED_EVENT;
            default -> null;
        };
        if (type == null) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("refundId", r.id.toString());
        data.put("paymentId", r.paymentId.toString());
        data.put("orderId", r.orderId.toString());
        data.put("orderNumber", r.orderNumber);
        data.put("amount", r.amount);
        data.put("currency", r.currency);
        if (r.status == RefundStatus.BLOCKED) {
            data.put("reason", r.blockedReason.name());
        }
        jdbc.update("""
                insert into payments.outbox_events (shop_id, id, type, version, payload, correlation_id)
                values (?, ?, ?, 1, ?::jsonb, ?)
                """, r.shopId, UUID.randomUUID(), type, json.writeValueAsString(data), MDC.get("X-Correlation-Id"));
    }

    private void journal(Refund r, RefundStatus previous) {
        journal(r, previous, "REFUND_" + r.status.name(), r.reference);
    }

    private void journal(Refund r, RefundStatus previous, String type, String reference) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("refundId", r.id.toString());
        detail.put("mode", r.mode.name());
        detail.put("attempt", r.attemptCount);
        if (previous != null) {
            detail.put("from", previous.name());
        }
        if (r.blockedReason != null) {
            detail.put("reason", r.blockedReason.name());
        }
        if (reference != null) {
            detail.put("reference", reference);
        }
        jdbc.update(
                INSERT_JOURNAL, r.shopId, r.paymentId, type, json.writeValueAsString(detail), r.shopId, r.paymentId);
    }

    private Refund read(ResultSet rs, int row) throws SQLException {
        var r = new Refund(rs.getObject("shop_id", UUID.class), rs.getObject("id", UUID.class), rs.getLong("version"));
        r.paymentId = rs.getObject("payment_id", UUID.class);
        r.orderId = rs.getObject("order_id", UUID.class);
        r.orderNumber = rs.getString("order_number");
        r.amount = rs.getLong("amount");
        r.currency = rs.getString("currency");
        r.mode = RefundMode.valueOf(rs.getString("mode"));
        r.cause = RefundCause.valueOf(rs.getString("cause"));
        r.status = RefundStatus.valueOf(rs.getString("status"));
        String reason = rs.getString("blocked_reason");
        r.blockedReason = reason == null ? null : RefundBlockedReason.valueOf(reason);
        Date declared = rs.getDate("declared_on");
        r.declaredOn = declared == null ? null : declared.toLocalDate();
        r.reference = rs.getString("reference");
        r.attemptStartedAt = instant(rs, "attempt_started_at");
        r.lastSentAt = instant(rs, "last_sent_at");
        r.contactId = rs.getString("contact_id");
        r.maybeSent = rs.getBoolean("maybe_sent");
        r.providerTransferId = rs.getString("provider_transfer_id");
        r.providerFeeAmount = rs.getObject("provider_fee_amount", Long.class);
        r.attemptCount = rs.getInt("attempt_count");
        r.failureCount = rs.getInt("failure_count");
        r.checkCount = rs.getInt("check_count");
        r.nextAttemptAt = instant(rs, "next_attempt_at");
        r.completedAt = instant(rs, "completed_at");
        r.createdAt = instant(rs, "created_at");
        return r;
    }

    private static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
