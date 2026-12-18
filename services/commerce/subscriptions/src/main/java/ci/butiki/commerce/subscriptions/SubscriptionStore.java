package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.tenancy.Country;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/**
 * Accès à la base des abonnements. {@code subscriptions.subscriptions} n'a pas de Row-Level Security (la tâche
 * planifiée la parcourt pour toutes les boutiques) ; le journal et les échéances en ont une : leurs écritures se
 * font dans le contexte de la boutique.
 */
@Repository
class SubscriptionStore {

    private static final String COLUMNS = """
            shop_id, owner_account_id, country, plan_code, status, trial_granted, trial_ends_at,
            current_period_start, current_period_end, grace_ends_at, grace_extension_seconds, paused_at,
            credit_periods, next_action_at, version""";

    private final JdbcTemplate jdbc;
    private final JsonMapper json = JsonMapper.builder().build();

    SubscriptionStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    void insert(Subscription s) {
        jdbc.update(
                """
                insert into subscriptions.subscriptions
                    (shop_id, owner_account_id, country, plan_code, status, trial_granted, trial_ends_at,
                     current_period_start, current_period_end, grace_ends_at, grace_extension_seconds, paused_at,
                     credit_periods, next_action_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                s.shopId,
                s.ownerAccountId,
                s.country.code(),
                s.planCode,
                s.status.name(),
                s.trialGranted,
                ts(s.trialEndsAt),
                ts(s.currentPeriodStart),
                ts(s.currentPeriodEnd),
                ts(s.graceEndsAt),
                s.graceExtension.toSeconds(),
                ts(s.pausedAt),
                s.creditPeriods,
                ts(s.nextActionAt));
    }

    /** Écrit l'état calculé ; refuse si la ligne a changé entre-temps (elle est normalement verrouillée). */
    void update(Subscription s) {
        int changed = jdbc.update(
                """
                update subscriptions.subscriptions
                set plan_code = ?, status = ?, trial_ends_at = ?, current_period_start = ?, current_period_end = ?,
                    grace_ends_at = ?, grace_extension_seconds = ?, paused_at = ?, credit_periods = ?,
                    next_action_at = ?, version = version + 1
                where shop_id = ? and version = ?
                """,
                s.planCode,
                s.status.name(),
                ts(s.trialEndsAt),
                ts(s.currentPeriodStart),
                ts(s.currentPeriodEnd),
                ts(s.graceEndsAt),
                s.graceExtension.toSeconds(),
                ts(s.pausedAt),
                s.creditPeriods,
                ts(s.nextActionAt),
                s.shopId,
                s.version);
        if (changed != 1) {
            throw new IllegalStateException("Abonnement modifié en même temps : " + s.shopId);
        }
    }

    Optional<Subscription> find(UUID shopId) {
        return jdbc
                .query("select " + COLUMNS + " from subscriptions.subscriptions where shop_id = ?", this::map, shopId)
                .stream()
                .findFirst();
    }

    /** Verrouille la ligne jusqu'à la fin de la transaction, en attendant si une autre la tient. */
    Optional<Subscription> lock(UUID shopId) {
        return jdbc
                .query(
                        "select " + COLUMNS + " from subscriptions.subscriptions where shop_id = ? for update",
                        this::map,
                        shopId)
                .stream()
                .findFirst();
    }

    /** Comme {@link #lock}, mais saute la ligne si une autre instance la traite déjà. */
    Optional<Subscription> lockIfFree(UUID shopId) {
        return jdbc
                .query(
                        "select " + COLUMNS
                                + " from subscriptions.subscriptions where shop_id = ? for update skip locked",
                        this::map,
                        shopId)
                .stream()
                .findFirst();
    }

    /** Boutiques dont le prochain pas est échu, les plus anciennes d'abord. Lecture sans verrou. */
    List<UUID> dueShopIds(Instant now, int limit) {
        return jdbc.queryForList("""
                select shop_id from subscriptions.subscriptions
                where next_action_at is not null and next_action_at <= ?
                order by next_action_at
                limit ?
                """, UUID.class, ts(now), limit);
    }

    boolean ownerHasTrial(UUID ownerAccountId) {
        Boolean found = jdbc.queryForObject("""
                select exists (select 1 from subscriptions.subscriptions
                               where owner_account_id = ? and trial_granted)
                """, Boolean.class, ownerAccountId);
        return Boolean.TRUE.equals(found);
    }

    /** Sérialise les créations de boutiques d'un même propriétaire : un seul essai, même en parallèle. */
    void lockOwner(UUID ownerAccountId) {
        jdbc.query(
                "select pg_advisory_xact_lock(hashtextextended(?, 0))",
                (ResultSet rs) -> null,
                ownerAccountId.toString());
    }

    void appendEvent(
            UUID shopId,
            String type,
            SubscriptionStatus from,
            SubscriptionStatus to,
            Map<String, Object> detail,
            String actor) {
        jdbc.update(
                """
                insert into subscriptions.subscription_events (shop_id, type, from_status, to_status, detail, actor)
                values (?, ?, ?, ?, ?::jsonb, ?)
                """,
                shopId,
                type,
                from == null ? null : from.name(),
                to.name(),
                json.writeValueAsString(detail),
                actor);
    }

    private static Timestamp ts(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private Subscription map(ResultSet rs, int row) throws SQLException {
        Subscription s = new Subscription(
                rs.getObject("shop_id", UUID.class),
                rs.getObject("owner_account_id", UUID.class),
                Country.of(rs.getString("country").strip()),
                rs.getLong("version"));
        s.planCode = rs.getString("plan_code");
        s.status = SubscriptionStatus.valueOf(rs.getString("status"));
        s.trialGranted = rs.getBoolean("trial_granted");
        s.trialEndsAt = instant(rs, "trial_ends_at");
        s.currentPeriodStart = instant(rs, "current_period_start");
        s.currentPeriodEnd = instant(rs, "current_period_end");
        s.graceEndsAt = instant(rs, "grace_ends_at");
        s.graceExtension = Duration.ofSeconds(rs.getLong("grace_extension_seconds"));
        s.pausedAt = instant(rs, "paused_at");
        s.creditPeriods = rs.getInt("credit_periods");
        s.nextActionAt = instant(rs, "next_action_at");
        return s;
    }
}
