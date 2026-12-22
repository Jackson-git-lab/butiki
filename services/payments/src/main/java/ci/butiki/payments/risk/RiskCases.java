package ci.butiki.payments.risk;

import java.sql.ResultSet;
import java.sql.SQLException;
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
        CONFIRMED
    }

    record Summary(
            UUID id,
            UUID shopId,
            SubjectType subjectType,
            UUID subjectId,
            int score,
            RiskLevel level,
            String status,
            boolean shadow,
            Instant createdAt,
            Instant updatedAt) {}

    record SignalView(String rule, int points, Map<String, Object> details, Instant triggeredAt) {}

    record DecisionView(UUID id, UUID actorId, String action, String reason, Instant createdAt) {}

    record Detail(Summary summary, List<SignalView> signals, List<DecisionView> decisions) {}

    static class NotFoundException extends RuntimeException {}

    static class NotOpenException extends RuntimeException {}

    static class InvalidReasonException extends RuntimeException {}

    static final int MAX_REASON = 500;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final JsonMapper json;

    RiskCases(JdbcTemplate jdbc, TransactionTemplate transactions, JsonMapper json) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.json = json;
    }

    List<Summary> list(String status, RiskLevel level, int limit, int offset) {
        return jdbc.query(
                """
                select id, shop_id, subject_type, subject_id, score, level, status, shadow, created_at, updated_at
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
                        select id, shop_id, subject_type, subject_id, score, level, status, shadow, created_at,
                               updated_at
                        from payments.risk_cases where id = ?
                        """, (rs, i) -> summary(rs), id).stream()
                .findFirst()
                .map(s -> new Detail(s, signals(s), decisions(id)));
    }

    Detail note(UUID id, UUID actor, String text, byte[] actorIpHash) {
        return record(id, actor, "NOTE", text, actorIpHash);
    }

    Detail decide(UUID id, UUID actor, Decision decision, String reason, byte[] actorIpHash) {
        return record(id, actor, decision.name(), reason, actorIpHash);
    }

    private Detail record(UUID id, UUID actor, String action, String text, byte[] actorIpHash) {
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
            if (!"NOTE".equals(action)) {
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
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }
}
