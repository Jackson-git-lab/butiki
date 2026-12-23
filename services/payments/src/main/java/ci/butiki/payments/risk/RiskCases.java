package ci.butiki.payments.risk;

import io.swagger.v3.oas.annotations.media.Schema;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Dossiers de risque vus par l'équipe : liste, détail avec règles et compteurs, notes et décisions. */
class RiskCases {

    enum Decision {
        FALSE_POSITIVE,
        CONFIRMED,
        /** Lève la retenue des reversements de la boutique. */
        RELEASE_HOLD,
        /** Prolonge la retenue en cours. */
        EXTEND_HOLD;

        boolean onHold() {
            return this == RELEASE_HOLD || this == EXTEND_HOLD;
        }
    }

    @Schema(name = "RiskSummary")
    record Summary(
            UUID id,
            UUID shopId,
            SubjectType subjectType,
            UUID subjectId,
            int score,
            RiskLevel level,
            String status,
            boolean shadow,
            boolean wouldHold,
            Instant holdUntil,
            Instant createdAt,
            Instant updatedAt) {}

    @Schema(name = "RiskSignal")
    record SignalView(String rule, int points, Map<String, Object> details, Instant triggeredAt) {}

    @Schema(name = "RiskDecisionEntry")
    record DecisionView(UUID id, UUID actorId, String action, String reason, Instant createdAt) {}

    /** @param shopHoldUntil fin de la retenue en cours sur les reversements de la boutique, sinon nul */
    @Schema(name = "RiskCaseDetail")
    record Detail(Summary summary, List<SignalView> signals, List<DecisionView> decisions, Instant shopHoldUntil) {}

    static class NotFoundException extends RuntimeException {}

    static class NotOpenException extends RuntimeException {}

    static class InvalidReasonException extends RuntimeException {}

    /** Aucune retenue en cours à lever ou à prolonger. */
    static class NoHoldException extends RuntimeException {}

    /** Durée de prolongation nulle, négative ou au-delà du maximum réglé. */
    static class InvalidExtensionException extends RuntimeException {}

    static final int MAX_REASON = 500;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final JsonMapper json;
    private final RiskProperties props;
    private final Clock clock;

    RiskCases(JdbcTemplate jdbc, TransactionTemplate transactions, JsonMapper json, RiskProperties props, Clock clock) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.json = json;
        this.props = props;
        this.clock = clock;
    }

    List<Summary> list(String status, RiskLevel level, int limit, int offset) {
        return jdbc.query(
                """
                select id, shop_id, subject_type, subject_id, score, level, status, shadow, would_hold, hold_until,
                       created_at, updated_at
                from payments.risk_cases
                where (?::text is null or status = ?) and (?::text is null or level = ?)
                order by updated_at desc, id limit ? offset ?
                """,
                (rs, i) -> summary(rs),
                status,
                status,
                level == null ? null : level.name(),
                level == null ? null : level.name(),
                limit,
                offset);
    }

    Optional<Detail> detail(UUID id) {
        return jdbc.query("""
                        select id, shop_id, subject_type, subject_id, score, level, status, shadow, would_hold,
                               hold_until, created_at, updated_at
                        from payments.risk_cases where id = ?
                        """, (rs, i) -> summary(rs), id).stream()
                .findFirst()
                .map(s -> new Detail(s, signals(s), decisions(id), shopHold(s.shopId())));
    }

    Detail note(UUID id, UUID actor, String text, byte[] actorIpHash) {
        return record(id, actor, "NOTE", text, actorIpHash, null);
    }

    /**
     * @param extendHours durée d'une prolongation ; vide, la durée de la retenue automatique
     */
    Detail decide(UUID id, UUID actor, Decision decision, String reason, Integer extendHours, byte[] actorIpHash) {
        if (!decision.onHold()) {
            return record(id, actor, decision.name(), reason, actorIpHash, null);
        }
        Duration extension = extendHours == null ? props.autoHold().duration() : Duration.ofHours(extendHours);
        if (decision == Decision.EXTEND_HOLD
                && (extension.isNegative()
                        || extension.isZero()
                        || extension.compareTo(props.autoHold().maxExtension()) > 0)) {
            throw new InvalidExtensionException();
        }
        return record(
                id,
                actor,
                decision == Decision.RELEASE_HOLD ? "HOLD_RELEASED" : "HOLD_EXTENDED",
                reason,
                actorIpHash,
                extension);
    }

    private Detail record(UUID id, UUID actor, String action, String text, byte[] actorIpHash, Duration extension) {
        String reason = text == null ? "" : text.strip();
        if (reason.length() < 3 || reason.length() > MAX_REASON) {
            throw new InvalidReasonException();
        }
        transactions.executeWithoutResult(tx -> {
            UUID shopId = jdbc
                    .query(
                            "select shop_id from payments.risk_cases where id = ? for update",
                            (rs, i) -> rs.getObject(1, UUID.class),
                            id)
                    .stream()
                    .findFirst()
                    .orElseThrow(NotFoundException::new);
            if (action.startsWith("HOLD_")) {
                changeHold(shopId, action, extension);
            } else if (!"NOTE".equals(action)) {
                int changed = jdbc.update("""
                        update payments.risk_cases set status = ?, version = version + 1
                        where id = ? and status = 'OPEN'
                        """, action, id);
                if (changed == 0) {
                    throw new NotOpenException();
                }
            }
            jdbc.update("""
                    insert into payments.risk_decisions (id, case_id, shop_id, actor_id, action, reason, actor_ip_hash)
                    values (?, ?, ?, ?, ?, ?, ?)
                    """, UUID.randomUUID(), id, shopId, actor, action, reason, actorIpHash);
        });
        return detail(id).orElseThrow(NotFoundException::new);
    }

    /** Lève ou prolonge la retenue de la boutique ; refusé s'il n'y en a pas, donc sans effet si on le rejoue. */
    private void changeHold(UUID shopId, String action, Duration extension) {
        Timestamp now = Timestamp.from(clock.instant());
        int changed = "HOLD_RELEASED".equals(action)
                ? jdbc.update("""
                        update payments.merchant_accounts set risk_hold_until = null
                        where shop_id = ? and risk_hold_until > ?
                        """, shopId, now)
                : jdbc.update("""
                        update payments.merchant_accounts
                        set risk_hold_until = risk_hold_until + make_interval(secs => ?)
                        where shop_id = ? and risk_hold_until > ?
                        """, (double) extension.toSeconds(), shopId, now);
        if (changed == 0) {
            throw new NoHoldException();
        }
        if ("HOLD_RELEASED".equals(action)) {
            // Les reversements en attente de la fin de la retenue repartent tout de suite ; ceux qu'un traitement
            // tient en ce moment reprennent leur rythme à sa fin.
            jdbc.update("""
                    update payments.payouts set next_attempt_at = ?
                    where shop_id = ? and status = 'HOLD' and next_attempt_at > ? and locked_until is null
                    """, now, shopId, now);
        }
    }

    private Instant shopHold(UUID shopId) {
        return jdbc
                .query(
                        "select risk_hold_until from payments.merchant_accounts"
                                + " where shop_id = ? and risk_hold_until > ?",
                        (rs, i) -> rs.getTimestamp(1).toInstant(),
                        shopId,
                        Timestamp.from(clock.instant()))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private List<SignalView> signals(Summary s) {
        return jdbc.query(
                """
                select rule, points, details::text as details, triggered_at from payments.risk_signals
                where shop_id = ? and subject_id = ? order by points desc, rule
                """,
                (rs, i) -> new SignalView(
                        rs.getString("rule"),
                        rs.getInt("points"),
                        read(rs.getString("details")),
                        rs.getTimestamp("triggered_at").toInstant()),
                s.shopId(),
                s.subjectId());
    }

    private List<DecisionView> decisions(UUID caseId) {
        return jdbc.query(
                """
                select id, actor_id, action, reason, created_at from payments.risk_decisions
                where case_id = ? order by created_at, id
                """,
                (rs, i) -> new DecisionView(
                        rs.getObject("id", UUID.class),
                        rs.getObject("actor_id", UUID.class),
                        rs.getString("action"),
                        rs.getString("reason"),
                        rs.getTimestamp("created_at").toInstant()),
                caseId);
    }

    private Map<String, Object> read(String details) {
        try {
            return json.readValue(details, new TypeReference<>() {});
        } catch (JacksonException e) {
            return Map.of();
        }
    }

    private static Summary summary(ResultSet rs) throws SQLException {
        return new Summary(
                rs.getObject("id", UUID.class),
                rs.getObject("shop_id", UUID.class),
                SubjectType.valueOf(rs.getString("subject_type")),
                rs.getObject("subject_id", UUID.class),
                rs.getInt("score"),
                RiskLevel.valueOf(rs.getString("level")),
                rs.getString("status"),
                rs.getBoolean("shadow"),
                rs.getBoolean("would_hold"),
                rs.getTimestamp("hold_until") == null
                        ? null
                        : rs.getTimestamp("hold_until").toInstant(),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }
}
