package ci.butiki.payments.platformpayout;

import ci.butiki.payments.review.Reviewer;
import ci.butiki.payments.review.TakenOverException;
import ci.butiki.payments.review.TransferReview;
import ci.butiki.payments.review.TransferReviews;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Accès aux virements quotidiens de Butiki. Avant un appel à Jèko, la ligne est réservée ({@code claim…}) ; un virement
 * n'appartient à aucune boutique, seules ses lignes y sont rattachées.
 */
@Repository
class PlatformPayoutStore {

    /** Sérialise la préparation du jour d'un pays entre les instances. */
    static final String LOCK_DAY = "select pg_advisory_xact_lock(hashtext(?))";

    static final String DAY_PLANNED = """
            select count(*) from payments.platform_payouts where country = ? and business_day = ?
            """;

    /** Encaissements d'abonnement réussis, pas encore rattachés à un virement. */
    static final String UNSWEPT = """
            select shop_id, id, merchant_amount from payments.payments p
            where purpose = 'SUBSCRIPTION' and platform_country = ? and currency = ? and status = 'SUCCEEDED'
              and merchant_amount > 0
              and not exists (select 1 from payments.platform_payout_items i
                              where i.shop_id = p.shop_id and i.payment_id = p.id)
            order by created_at, id
            """;

    static final String INSERT = """
            insert into payments.platform_payouts
                (id, country, business_day, chunk, amount, currency, status, next_attempt_at)
            values (?, ?, ?, ?, ?, ?, 'PENDING', ?)
            """;

    static final String INSERT_ITEM = """
            insert into payments.platform_payout_items (payout_id, shop_id, payment_id, amount) values (?, ?, ?, ?)
            """;

    static final String FIND = "select * from payments.platform_payouts where id = ?";

    static final String NOTIFIED = "select payout_id from payments.platform_payout_attempts where reference = ?";

    static final String OPEN_ATTEMPT = """
            select * from payments.platform_payout_attempts where payout_id = ? and status = 'OPEN'
            """;

    static final String FAILED_ATTEMPT = """
            select * from payments.platform_payout_attempts where payout_id = ? and reference = ? and status = 'FAILED'
            """;

    /** Atomique : deux relances en même temps n'en font qu'une. */
    static final String RETRY = """
            update payments.platform_payouts set
                status = 'PENDING', blocked_reason = null, failure_count = 0, check_count = 0,
                next_attempt_at = ?, locked_until = null, version = version + 1
            where id = ? and status = 'BLOCKED' and blocked_reason <> 'REVIEW_REQUIRED'
            returning *
            """;

    static final String CLAIM = """
            update payments.platform_payouts set version = version + 1, locked_until = ?
            where id = ? and (locked_until is null or locked_until < ?)
            returning *
            """;

    static final String CLAIM_DUE = """
            update payments.platform_payouts set version = version + 1, locked_until = ?
            where id in (
                select id from payments.platform_payouts
                where next_attempt_at <= ? and (locked_until is null or locked_until < ?)
                order by next_attempt_at limit 1
                for update skip locked)
            returning *
            """;

    static final String RELEASE =
            "update payments.platform_payouts set locked_until = null where id = ? and version = ?";

    static final String UPDATE = """
            update payments.platform_payouts set
                status = ?, blocked_reason = ?, attempt_count = ?, failure_count = ?, check_count = ?,
                next_attempt_at = ?, provider_fee_amount = ?, paid_at = ?
            where id = ? and version = ?
            """;

    /** Référence, destinataire et montant d'un essai ne sont jamais réécrits. */
    static final String SAVE_ATTEMPT = """
            insert into payments.platform_payout_attempts
                (payout_id, number, reference, contact_id, amount, status, maybe_sent, provider_transfer_id,
                 error_code, created_at, last_sent_at)
            values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            on conflict (payout_id, number) do update set
                status = excluded.status, maybe_sent = excluded.maybe_sent,
                provider_transfer_id = excluded.provider_transfer_id, error_code = excluded.error_code,
                last_sent_at = excluded.last_sent_at
            """;

    static final String ACCOUNT = "select * from payments.platform_accounts where country = ?";

    static final String INSERT_ACCOUNT = """
            insert into payments.platform_accounts (country, payout_contact_id, payout_number_hash)
            values (?, ?, ?) on conflict (country) do nothing
            """;

    static final String UPDATE_ACCOUNT = """
            update payments.platform_accounts set
                payout_contact_id = ?, payout_number_hash = ?, payouts_hold_until = ?, version = version + 1
            where country = ? and version = ?
            """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final TransferReviews reviews;
    private final Clock clock;

    PlatformPayoutStore(JdbcTemplate jdbc, TransactionTemplate transactions, TransferReviews reviews, Clock clock) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.reviews = reviews;
        this.clock = clock;
    }

    /**
     * Prépare le virement du jour d'un pays : tous les encaissements pas encore reversés, découpés en parts d'au plus
     * {@code maxAmount}. Une seule préparation par pays et par jour : une fois le jour préparé, les paiements confirmés ensuite
     * attendent demain.
     *
     * @return les virements créés ; vide si le jour est déjà préparé ou s'il n'y a rien à reverser
     */
    List<UUID> plan(String country, String currency, LocalDate day, long maxAmount) {
        return transactions.execute(tx -> {
            jdbc.queryForList(LOCK_DAY, "platform-payout:" + country);
            if (jdbc.queryForObject(DAY_PLANNED, Long.class, country, day) > 0) {
                return List.<UUID>of();
            }
            record Line(UUID shopId, UUID paymentId, long amount) {}
            List<Line> lines = jdbc.query(
                    UNSWEPT,
                    (rs, row) -> new Line(
                            rs.getObject("shop_id", UUID.class),
                            rs.getObject("id", UUID.class),
                            rs.getLong("merchant_amount")),
                    country,
                    currency);
            List<UUID> created = new ArrayList<>();
            int chunk = 0;
            for (List<Line> part : split(lines, maxAmount, Line::amount)) {
                UUID id = UUID.randomUUID();
                insert(
                        id,
                        country,
                        day,
                        ++chunk,
                        part.stream().mapToLong(Line::amount).sum(),
                        currency);
                for (Line item : part) {
                    jdbc.update(INSERT_ITEM, id, item.shopId(), item.paymentId(), item.amount());
                }
                created.add(id);
            }
            return created;
        });
    }

    /** Parts successives dont la somme ne dépasse pas {@code max} ; une ligne plus grosse que {@code max} a sa part. */
    static <T> List<List<T>> split(List<T> lines, long max, java.util.function.ToLongFunction<T> amount) {
        List<List<T>> parts = new ArrayList<>();
        List<T> part = new ArrayList<>();
        long sum = 0;
        for (T line : lines) {
            long value = amount.applyAsLong(line);
            if (!part.isEmpty() && sum + value > max) {
                parts.add(part);
                part = new ArrayList<>();
                sum = 0;
            }
            part.add(line);
            sum += value;
        }
        if (!part.isEmpty()) {
            parts.add(part);
        }
        return parts;
    }

    private void insert(UUID id, String country, LocalDate day, int chunk, long amount, String currency) {
        jdbc.update(INSERT, id, country, day, chunk, amount, currency, timestamp(clock.instant()));
    }

    Optional<PlatformPayout> find(UUID id) {
        return jdbc.query(FIND, this::read, id).stream().findFirst().map(this::withAttempt);
    }

    /** Le virement désigné par un webhook. */
    Optional<UUID> findNotified(String reference) {
        return jdbc.queryForList(NOTIFIED, UUID.class, reference).stream().findFirst();
    }

    /** Vide si un autre traitement tient la ligne. */
    Optional<PlatformPayout> claim(UUID id, Duration lease) {
        Instant now = clock.instant();
        return jdbc.query(CLAIM, this::read, timestamp(now.plus(lease)), id, timestamp(now)).stream()
                .findFirst()
                .map(this::withAttempt);
    }

    Optional<PlatformPayout> claimDue(Duration lease) {
        Instant now = clock.instant();
        return jdbc.query(CLAIM_DUE, this::read, timestamp(now.plus(lease)), timestamp(now), timestamp(now)).stream()
                .findFirst()
                .map(this::withAttempt);
    }

    void release(PlatformPayout p) {
        jdbc.update(RELEASE, p.id, p.version);
    }

    /** Enregistre le virement réservé ; refusé si un autre traitement l'a repris entre-temps. */
    void save(PlatformPayout p) {
        transactions.executeWithoutResult(tx -> {
            int updated = jdbc.update(
                    UPDATE,
                    p.status.name(),
                    p.blockedReason == null ? null : p.blockedReason.name(),
                    p.attemptCount,
                    p.failureCount,
                    p.checkCount,
                    timestamp(p.nextAttemptAt),
                    p.providerFeeAmount,
                    timestamp(p.paidAt),
                    p.id,
                    p.version);
            if (updated != 1) {
                throw new TakenOverException("Virement " + p.id);
            }
            if (p.attempt != null) {
                saveAttempt(p, p.attempt);
            }
        });
    }

    private void saveAttempt(PlatformPayout p, PlatformPayoutAttempt a) {
        jdbc.update(
                SAVE_ATTEMPT,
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

    /** Enregistre l'effet d'une décision de l'équipe et sa trace, ensemble ou pas du tout. */
    void saveReviewed(PlatformPayout p, TransferReview review) {
        transactions.executeWithoutResult(tx -> {
            save(p);
            reviews.record(review);
        });
    }

    /**
     * Rend au virement un essai écarté à tort.
     *
     * @param dropped essai ouvert depuis, sûrement pas parti, ou {@code null}
     */
    void reattach(PlatformPayout p, PlatformPayoutAttempt dropped) {
        transactions.executeWithoutResult(tx -> {
            if (dropped != null) {
                saveAttempt(p, dropped);
            }
            save(p);
        });
    }

    /** Remet un virement bloqué dans la file, avec la trace de qui l'a demandé ; vide s'il ne peut pas être relancé. */
    Optional<PlatformPayout> retry(UUID id, String reason, Reviewer reviewer) {
        return transactions.execute(tx -> {
            Optional<PlatformPayout> retried = jdbc.query(RETRY, this::read, timestamp(clock.instant()), id).stream()
                    .findFirst();
            retried.ifPresent(p -> reviews.recordRetry(p.id, reason, reviewer));
            return retried;
        });
    }

    /** L'essai de cette référence, s'il est connu comme échoué ou jamais parti. */
    Optional<PlatformPayoutAttempt> failedAttempt(UUID payoutId, String reference) {
        return jdbc.query(FAILED_ATTEMPT, this::readAttempt, payoutId, reference).stream()
                .findFirst();
    }

    /** Contact Wave de Butiki d'un pays. */
    record Account(String country, String contactId, String numberHash, Instant holdUntil, long version) {}

    Optional<Account> account(String country) {
        return jdbc
                .query(
                        ACCOUNT,
                        (rs, row) -> new Account(
                                rs.getString("country"),
                                rs.getString("payout_contact_id"),
                                rs.getString("payout_number_hash"),
                                instant(rs, "payouts_hold_until"),
                                rs.getLong("version")),
                        country)
                .stream()
                .findFirst();
    }

    /** Faux si un autre traitement l'a créé en même temps. */
    boolean insertAccount(String country, String contactId, String numberHash) {
        return jdbc.update(INSERT_ACCOUNT, country, contactId, numberHash) == 1;
    }

    /** Faux si le compte a changé entre-temps. */
    boolean updateAccount(Account previous, String contactId, String numberHash, Instant holdUntil) {
        return jdbc.update(
                        UPDATE_ACCOUNT,
                        contactId,
                        numberHash,
                        timestamp(holdUntil),
                        previous.country(),
                        previous.version())
                == 1;
    }

    private PlatformPayout withAttempt(PlatformPayout p) {
        p.attempt = jdbc.query(OPEN_ATTEMPT, this::readAttempt, p.id).stream()
                .findFirst()
                .orElse(null);
        return p;
    }

    private PlatformPayoutAttempt readAttempt(ResultSet rs, int row) throws SQLException {
        var a = new PlatformPayoutAttempt(
                rs.getInt("number"),
                rs.getString("reference"),
                rs.getString("contact_id"),
                rs.getLong("amount"),
                instant(rs, "created_at"));
        a.status = PlatformPayoutAttempt.Status.valueOf(rs.getString("status"));
        a.maybeSent = rs.getBoolean("maybe_sent");
        a.providerTransferId = rs.getString("provider_transfer_id");
        a.errorCode = rs.getString("error_code");
        a.lastSentAt = instant(rs, "last_sent_at");
        return a;
    }

    private PlatformPayout read(ResultSet rs, int row) throws SQLException {
        var p = new PlatformPayout(rs.getObject("id", UUID.class), rs.getLong("version"));
        p.country = rs.getString("country");
        p.businessDay = rs.getObject("business_day", LocalDate.class);
        p.chunk = rs.getInt("chunk");
        p.amount = rs.getLong("amount");
        p.currency = rs.getString("currency");
        p.status = PlatformPayoutStatus.valueOf(rs.getString("status"));
        String reason = rs.getString("blocked_reason");
        p.blockedReason = reason == null ? null : PlatformBlockedReason.valueOf(reason);
        p.attemptCount = rs.getInt("attempt_count");
        p.failureCount = rs.getInt("failure_count");
        p.checkCount = rs.getInt("check_count");
        p.nextAttemptAt = instant(rs, "next_attempt_at");
        long fee = rs.getLong("provider_fee_amount");
        p.providerFeeAmount = rs.wasNull() ? null : fee;
        p.paidAt = instant(rs, "paid_at");
        return p;
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }
}
