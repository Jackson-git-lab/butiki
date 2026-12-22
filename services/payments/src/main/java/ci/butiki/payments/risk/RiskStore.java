package ci.butiki.payments.risk;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Accès aux tables de risque : écriture des observations et des signaux, comptages sur fenêtres courtes. */
class RiskStore {

    /** Ce que l'on sait d'une commande à sa création. */
    record OrderFacts(String phoneHash, String nameHash, String ipHash, String paymentMethod, Long amount) {}

    record Count(long count, long distinct) {}

    /** Médiane des commandes payées et p99 des volumes quotidiens de la devise. */
    record ShopStats(long median, int paidCount, Long p99Daily) {}

    private final JdbcTemplate jdbc;
    private final JsonMapper json;

    RiskStore(JdbcTemplate jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    // ---- Observations

    boolean insertObservation(RiskEvent e, String payerHash) {
        return jdbc.update(
                        """
                        insert into payments.risk_observations (shop_id, id, kind, order_id, payment_id, phone_hash,
                            ip_hash, name_hash, payer_hash, payment_method, reason, amount, currency, occurred_at)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        on conflict do nothing
                        """,
                        e.shopId(),
                        e.id(),
                        e.kind().name(),
                        e.orderId(),
                        e.paymentId(),
                        e.phoneHash(),
                        e.ipHash(),
                        e.nameHash(),
                        payerHash,
                        e.paymentMethod(),
                        e.reason(),
                        e.amount(),
                        e.currency(),
                        Timestamp.from(e.occurredAt()))
                == 1;
    }

    Optional<OrderFacts> orderFacts(UUID shopId, UUID orderId) {
        return jdbc
                .query(
                        """
                        select phone_hash, name_hash, ip_hash, payment_method, amount from payments.risk_observations
                        where shop_id = ? and order_id = ? and kind = 'ORDER_CREATED' limit 1
                        """,
                        (rs, i) -> new OrderFacts(
                                rs.getString("phone_hash"),
                                rs.getString("name_hash"),
                                rs.getString("ip_hash"),
                                rs.getString("payment_method"),
                                (Long) rs.getObject("amount")),
                        shopId,
                        orderId)
                .stream()
                .findFirst();
    }

    /** Numéro du payeur d'un paiement : chiffré tant qu'il est gardé, sinon son empreinte. */
    Optional<PayerNumber> payerNumber(UUID shopId, UUID paymentId) {
        return jdbc
                .query(
                        """
                        select payer_number_enc, secret_key_version, payer_number_hash from payments.payments
                        where shop_id = ? and id = ?
                        """,
                        (rs, i) -> new PayerNumber(
                                rs.getBytes("payer_number_enc"),
                                rs.getInt("secret_key_version"),
                                rs.getString("payer_number_hash")),
                        shopId,
                        paymentId)
                .stream()
                .findFirst();
    }

    record PayerNumber(byte[] encrypted, int keyVersion, String hash) {}

    // ---- Comptages (fenêtre ]from, to])

    long ordersByPhone(UUID shopId, String phone, Instant from, Instant to) {
        return count("""
                select count(*) from payments.risk_observations
                where phone_hash = ? and shop_id = ? and kind = 'ORDER_CREATED' and occurred_at > ? and occurred_at <= ?
                """, phone, shopId, from, to);
    }

    long shopsByPhone(String phone, Instant from, Instant to) {
        return count("""
                select count(distinct shop_id) from payments.risk_observations
                where phone_hash = ? and kind = 'ORDER_CREATED' and occurred_at > ? and occurred_at <= ?
                """, phone, from, to);
    }

    Count ordersByIp(String ip, Instant from, Instant to) {
        return jdbc.queryForObject(
                """
                select count(*), count(distinct phone_hash) from payments.risk_observations
                where ip_hash = ? and kind = 'ORDER_CREATED' and occurred_at > ? and occurred_at <= ?
                """, (rs, i) -> new Count(rs.getLong(1), rs.getLong(2)), ip, Timestamp.from(from), Timestamp.from(to));
    }

    long failuresByPhone(String phone, Instant from, Instant to) {
        return count("""
                select count(*) from payments.risk_observations
                where phone_hash = ? and kind = 'PAYMENT_FAILED' and reason <> 'EXPIRED'
                  and occurred_at > ? and occurred_at <= ?
                """, phone, from, to);
    }

    long failuresByOrder(UUID shopId, UUID orderId, Instant from, Instant to) {
        return count("""
                select count(*) from payments.risk_observations
                where shop_id = ? and order_id = ? and kind = 'PAYMENT_FAILED' and reason <> 'EXPIRED'
                  and occurred_at > ? and occurred_at <= ?
                """, shopId, orderId, from, to);
    }

    long distinctNamesByPhone(String phone, Instant from, Instant to) {
        return count("""
                select count(distinct name_hash) from payments.risk_observations
                where phone_hash = ? and kind = 'ORDER_CREATED' and name_hash is not null
                  and occurred_at > ? and occurred_at <= ?
                """, phone, from, to);
    }

    long countByShop(UUID shopId, RiskEvent.Kind kind, Instant from, Instant to) {
        return count("""
                select count(*) from payments.risk_observations
                where shop_id = ? and kind = ? and occurred_at > ? and occurred_at <= ?
                """, shopId, kind.name(), from, to);
    }

    /** Commandes payées de la boutique dans la fenêtre : nombre et montant total. */
    Count paidByShop(UUID shopId, String currency, Instant from, Instant to) {
        return jdbc.queryForObject(
                """
                select count(*), coalesce(sum(amount), 0) from payments.risk_observations
                where shop_id = ? and currency = ? and kind = 'PAYMENT_CONFIRMED' and occurred_at > ? and occurred_at <= ?
                """,
                (rs, i) -> new Count(rs.getLong(1), rs.getLong(2)),
                shopId,
                currency,
                Timestamp.from(from),
                Timestamp.from(to));
    }

    long refundsByPayer(String payer, Instant from, Instant to) {
        return count("""
                select count(*) from payments.risk_observations
                where payer_hash = ? and kind = 'ORDER_REFUNDED' and occurred_at > ? and occurred_at <= ?
                """, payer, from, to);
    }

    /** Annulations de commandes payées à la livraison par le même numéro : nombre, et boutiques distinctes. */
    Count codCancellationsByPhone(String phone, Instant from, Instant to) {
        return jdbc.queryForObject(
                """
                select count(*), count(distinct shop_id) from payments.risk_observations
                where phone_hash = ? and kind = 'ORDER_CANCELLED' and payment_method = 'CASH_ON_DELIVERY'
                  and occurred_at > ? and occurred_at <= ?
                """,
                (rs, i) -> new Count(rs.getLong(1), rs.getLong(2)),
                phone,
                Timestamp.from(from),
                Timestamp.from(to));
    }

    Optional<ShopStats> shopStats(UUID shopId, String currency) {
        return jdbc
                .query(
                        """
                        select median_amount, paid_count, p99_daily_amount from payments.risk_shop_stats
                        where shop_id = ? and currency = ?
                        """,
                        (rs, i) -> new ShopStats(rs.getLong("median_amount"), rs.getInt("paid_count"), (Long)
                                rs.getObject("p99_daily_amount")),
                        shopId,
                        currency)
                .stream()
                .findFirst();
    }

    /** Dernier passage du compte de paiement à {@code READY}. */
    Optional<Instant> readySince(UUID shopId) {
        return jdbc
                .query(
                        """
                        select max(at) from payments.merchant_account_changes
                        where shop_id = ? and kind = 'STATUS' and to_value = 'READY'
                        """,
                        (rs, i) -> rs.getTimestamp(1) == null
                                ? null
                                : rs.getTimestamp(1).toInstant(),
                        shopId)
                .stream()
                .filter(java.util.Objects::nonNull)
                .findFirst();
    }

    // ---- Signaux et dossiers

    void upsertSignal(UUID shopId, RiskHit hit, Instant at) {
        jdbc.update(
                """
                insert into payments.risk_signals (shop_id, id, subject_type, subject_id, rule, points, details,
                    triggered_at)
                values (?, ?, ?, ?, ?, ?, ?::jsonb, ?)
                on conflict (shop_id, subject_id, rule) do update set
                    points = greatest(payments.risk_signals.points, excluded.points),
                    details = excluded.details,
                    triggered_at = greatest(payments.risk_signals.triggered_at, excluded.triggered_at)
                """,
                shopId,
                UUID.randomUUID(),
                hit.subjectType().name(),
                hit.subjectId(),
                hit.rule().name(),
                hit.points(),
                write(hit.details()),
                Timestamp.from(at));
    }

    int score(UUID shopId, UUID subjectId, Instant since) {
        Integer score = jdbc.queryForObject("""
                select coalesce(sum(points), 0) from payments.risk_signals
                where shop_id = ? and subject_id = ? and triggered_at > ?
                """, Integer.class, shopId, subjectId, Timestamp.from(since));
        return score == null ? 0 : score;
    }

    /** Ce que le dossier d'un sujet porte déjà : sert à ne poser la retenue et l'alerte qu'une fois. */
    record CaseState(UUID id, RiskLevel flaggedLevel, Instant holdUntil) {}

    void upsertCase(
            UUID shopId,
            SubjectType type,
            UUID subjectId,
            int score,
            RiskLevel level,
            boolean shadow,
            boolean wouldHold) {
        jdbc.update("""
                insert into payments.risk_cases
                    (shop_id, id, subject_type, subject_id, score, level, shadow, would_hold)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                on conflict (shop_id, subject_type, subject_id) do update set
                    score = excluded.score, level = excluded.level, shadow = excluded.shadow,
                    would_hold = payments.risk_cases.would_hold or excluded.would_hold,
                    version = payments.risk_cases.version + 1
                """, shopId, UUID.randomUUID(), type.name(), subjectId, score, level.name(), shadow, wouldHold);
    }

    Optional<CaseState> caseState(UUID shopId, SubjectType type, UUID subjectId) {
        return jdbc
                .query(
                        """
                        select id, flagged_level, hold_until from payments.risk_cases
                        where shop_id = ? and subject_type = ? and subject_id = ?
                        """,
                        (rs, i) -> new CaseState(
                                rs.getObject("id", UUID.class),
                                rs.getString("flagged_level") == null
                                        ? null
                                        : RiskLevel.valueOf(rs.getString("flagged_level")),
                                rs.getTimestamp("hold_until") == null
                                        ? null
                                        : rs.getTimestamp("hold_until").toInstant()),
                        shopId,
                        type.name(),
                        subjectId)
                .stream()
                .findFirst();
    }

    /**
     * Retient les reversements de la boutique jusqu'à {@code until} (jamais moins que la retenue déjà posée) et trace la
     * retenue sur le dossier et dans le journal des décisions.
     *
     * @return vrai si la boutique a un compte de paiement à retenir
     */
    boolean placeHold(UUID shopId, UUID caseId, Instant until) {
        boolean account = jdbc.update("""
                        update payments.merchant_accounts
                        set risk_hold_until = greatest(coalesce(risk_hold_until, ?), ?)
                        where shop_id = ?
                        """, Timestamp.from(until), Timestamp.from(until), shopId) > 0;
        jdbc.update(
                "update payments.risk_cases set hold_until = ? where shop_id = ? and id = ?",
                Timestamp.from(until),
                shopId,
                caseId);
        jdbc.update(
                """
                insert into payments.risk_decisions (id, case_id, shop_id, actor_id, action, reason)
                values (?, ?, ?, ?, 'HOLD_PLACED', ?)
                """, UUID.randomUUID(), caseId, shopId, SYSTEM_ACTOR, "Retenue automatique : palier REVIEW atteint");
        return account;
    }

    /** Acteur du journal pour une décision du moteur lui-même. */
    static final UUID SYSTEM_ACTOR = new UUID(0, 0);

    /** Fin de la retenue actuelle de la boutique, si elle court encore. */
    Optional<Instant> activeHold(UUID shopId, Instant now) {
        return jdbc
                .query(
                        "select risk_hold_until from payments.merchant_accounts"
                                + " where shop_id = ? and risk_hold_until > ?",
                        (rs, i) -> rs.getTimestamp(1).toInstant(),
                        shopId,
                        Timestamp.from(now))
                .stream()
                .findFirst();
    }

    void markFlagged(UUID shopId, UUID caseId, RiskLevel level) {
        jdbc.update(
                "update payments.risk_cases set flagged_level = ? where shop_id = ? and id = ?",
                level.name(),
                shopId,
                caseId);
    }

    /** Codes des règles déclenchées pour un sujet : ce que l'alerte peut dire, sans donnée de personne. */
    List<String> ruleCodes(UUID shopId, UUID subjectId) {
        return jdbc.queryForList(
                "select rule from payments.risk_signals where shop_id = ? and subject_id = ? order by points desc, rule",
                String.class,
                shopId,
                subjectId);
    }

    /** Publie {@code payments.risk.flagged} dans la transaction en cours (patron outbox). */
    void publishFlagged(UUID shopId, Map<String, Object> data) {
        jdbc.update("""
                insert into payments.outbox_events (shop_id, id, type, version, payload, correlation_id)
                values (?, ?, ?, 1, ?::jsonb, ?)
                """, shopId, UUID.randomUUID(), FLAGGED, write(data), MDC.get("X-Correlation-Id"));
    }

    static final String FLAGGED = "payments.risk.flagged";

    /** Paiements dont le montant payé diffère de l'attendu, vus depuis {@code since}. */
    List<MismatchedPayment> mismatchedPayments(Instant since) {
        return jdbc.query("""
                select shop_id, id, order_id, paid_amount, gross_amount, updated_at from payments.payments
                where status = 'AMOUNT_MISMATCH' and purpose = 'ORDER' and updated_at > ?
                """, (ResultSet rs, int i) -> mismatch(rs), Timestamp.from(since));
    }

    record MismatchedPayment(UUID shopId, UUID paymentId, UUID orderId, long paid, long expected, Instant at) {}

    private static MismatchedPayment mismatch(ResultSet rs) throws SQLException {
        return new MismatchedPayment(
                rs.getObject("shop_id", UUID.class),
                rs.getObject("id", UUID.class),
                rs.getObject("order_id", UUID.class),
                rs.getLong("paid_amount"),
                rs.getLong("gross_amount"),
                rs.getTimestamp("updated_at").toInstant());
    }

    // ---- Tâche quotidienne

    int refreshStats(Instant now) {
        return jdbc.update("""
                insert into payments.risk_shop_stats (shop_id, currency, median_amount, paid_count, p99_daily_amount,
                    computed_at)
                with paid as (
                    select shop_id, currency, amount, occurred_at from payments.risk_observations
                    where kind = 'PAYMENT_CONFIRMED' and amount is not null and currency is not null and occurred_at > ?
                ), per_shop as (
                    select shop_id, currency, percentile_cont(0.5) within group (order by amount) as median,
                           count(*) as paid_count
                    from paid group by shop_id, currency
                ), daily as (
                    select shop_id, currency, date_trunc('day', occurred_at) as day, sum(amount) as volume
                    from paid group by shop_id, currency, date_trunc('day', occurred_at)
                ), p99 as (
                    select currency, percentile_cont(0.99) within group (order by volume) as p from daily group by currency
                )
                select s.shop_id, s.currency, s.median::bigint, s.paid_count, p99.p::bigint, ?
                from per_shop s join p99 on p99.currency = s.currency
                on conflict (shop_id, currency) do update set
                    median_amount = excluded.median_amount, paid_count = excluded.paid_count,
                    p99_daily_amount = excluded.p99_daily_amount, computed_at = excluded.computed_at
                """, Timestamp.from(now.minus(java.time.Duration.ofDays(30))), Timestamp.from(now));
    }

    /** Supprime ce qui a dépassé sa durée de conservation ; les décisions, en ajout seul, restent. */
    int[] purge(Instant now, RiskProperties p) {
        return new int[] {
            jdbc.update(
                    "delete from payments.risk_observations where occurred_at < ?",
                    Timestamp.from(now.minus(p.observationRetention()))),
            jdbc.update(
                    "delete from payments.risk_signals where triggered_at < ?",
                    Timestamp.from(now.minus(p.signalRetention()))),
            jdbc.update(
                    "delete from payments.risk_cases where updated_at < ?",
                    Timestamp.from(now.minus(p.caseRetention()))),
            jdbc.update(
                    "delete from payments.risk_shop_stats where computed_at < ?",
                    Timestamp.from(now.minus(java.time.Duration.ofDays(2))))
        };
    }

    Count openCases(RiskLevel level) {
        return jdbc.queryForObject(
                "select count(*), 0 from payments.risk_cases where status = 'OPEN' and level = ?",
                (rs, i) -> new Count(rs.getLong(1), 0),
                level.name());
    }

    private long count(String sql, Object... args) {
        Object[] bound = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            bound[i] = args[i] instanceof Instant instant ? Timestamp.from(instant) : args[i];
        }
        Long n = jdbc.queryForObject(sql, Long.class, bound);
        return n == null ? 0 : n;
    }

    private String write(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JacksonException e) {
            throw new IllegalStateException("Compteurs illisibles", e);
        }
    }
}
