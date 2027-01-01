package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.subscriptions.AdminPlanViews.AdminPlan;
import ci.butiki.commerce.subscriptions.AdminPlanViews.AdminPlanCurrency;
import ci.butiki.commerce.subscriptions.AdminPlanViews.AdminPlanList;
import ci.butiki.commerce.subscriptions.AdminPlanViews.AdminPlanPrice;
import ci.butiki.commerce.subscriptions.SubscriptionRejectedException.Reason;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.PlanLimits;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Offres et prix gérés par l'équipe. Un prix ne se modifie pas : on ajoute une ligne datée, annoncée
 * {@value #NOTICE_DAYS} jours à l'avance, sauf pour le premier prix d'une devise. Chaque changement est journalisé
 * dans la même transaction.
 */
@Service
class AdminPlans {

    static final int NOTICE_DAYS = 30;
    /** Un prix ne s'efface pas : une date trop lointaine est une faute de frappe. */
    private static final int MAX_SCHEDULE_DAYS = 366;

    private static final long MAX_AMOUNT = 1_000_000_000L;
    private static final int REASON_MIN = 3;
    private static final int REASON_MAX = 500;

    private final Plans plans;
    private final JdbcTemplate jdbc;
    private final SubscriptionProperties properties;
    private final Clock clock;
    private final JsonMapper json = JsonMapper.builder().build();

    AdminPlans(Plans plans, JdbcTemplate jdbc, SubscriptionProperties properties, Clock clock) {
        this.plans = plans;
        this.jdbc = jdbc;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    AdminPlanList list() {
        Instant now = clock.instant();
        Set<String> active = plans.activeCodes();
        List<AdminPlan> views = plans.all().stream()
                .map(plan -> view(plan, active.contains(plan.code()), now))
                .toList();
        List<AdminPlanCurrency> currencies = Arrays.stream(Country.values())
                .map(country -> new AdminPlanCurrency(country.currency().getCurrencyCode(), country.currencyExponent()))
                .distinct()
                .toList();
        return new AdminPlanList(views, currencies, properties.trialDays(), NOTICE_DAYS);
    }

    @Transactional
    AdminPlan addPrice(String code, String currency, Long amount, Instant validFrom, String reason, UUID actor) {
        String motive = reason(reason);
        if (amount == null
                || amount <= 0
                || amount > MAX_AMOUNT
                || Arrays.stream(Country.values())
                        .noneMatch(c -> c.currency().getCurrencyCode().equals(currency))) {
            throw new SubscriptionRejectedException(Reason.INVALID_PLAN_CHANGE);
        }
        boolean active = lock(code);
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        Integer existing = jdbc.queryForObject(
                "select count(*) from subscriptions.plan_prices where plan_code = ? and currency = ?",
                Integer.class,
                code,
                currency);
        boolean first = existing == null || existing == 0;
        Instant start = validFrom != null ? validFrom.truncatedTo(ChronoUnit.MICROS) : first ? now : null;
        if (start == null || !first && start.isBefore(now.plus(Duration.ofDays(NOTICE_DAYS)))) {
            throw new SubscriptionRejectedException(Reason.PRICE_NOTICE);
        }
        if (start.isBefore(now) || start.isAfter(now.plus(Duration.ofDays(MAX_SCHEDULE_DAYS)))) {
            throw new SubscriptionRejectedException(Reason.INVALID_PLAN_CHANGE);
        }
        Map<String, Object> before = plans.price(code, currency, now)
                .map(previous -> Map.<String, Object>of("currency", currency, "amount", previous))
                .orElse(null);
        try {
            jdbc.update(
                    "insert into subscriptions.plan_prices (plan_code, currency, amount, valid_from) values (?, ?, ?, ?)",
                    code,
                    currency,
                    amount,
                    Timestamp.from(start));
        } catch (DuplicateKeyException e) {
            throw new SubscriptionRejectedException(Reason.PRICE_EXISTS);
        }
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("currency", currency);
        after.put("amount", amount);
        after.put("validFrom", start.toString());
        journal(code, "PRICE_ADDED", before, after, motive, actor, now);
        return view(code, active, now);
    }

    /** Sans effet, et sans ligne au journal, si l'offre est déjà dans l'état demandé. */
    @Transactional
    AdminPlan setAvailability(String code, Boolean available, String reason, UUID actor) {
        String motive = reason(reason);
        if (available == null) {
            throw new SubscriptionRejectedException(Reason.INVALID_PLAN_CHANGE);
        }
        boolean active = lock(code);
        Instant now = clock.instant();
        if (active != available) {
            if (available
                    && plans.currentAndUpcomingPrices(code, now).stream()
                            .noneMatch(price -> !price.validFrom().isAfter(now))) {
                throw new SubscriptionRejectedException(Reason.PLAN_WITHOUT_PRICE);
            }
            if (!available && Plans.DEFAULT.equals(code)) {
                throw new SubscriptionRejectedException(Reason.DEFAULT_PLAN);
            }
            jdbc.update("update subscriptions.plans set active = ? where code = ?", available, code);
            journal(
                    code,
                    available ? "ACTIVATED" : "DEACTIVATED",
                    Map.of("active", active),
                    Map.of("active", available),
                    motive,
                    actor,
                    now);
        }
        return view(code, available, now);
    }

    /** Verrouille l'offre : deux changements de la même offre se font l'un après l'autre. */
    private boolean lock(String code) {
        return jdbc
                .queryForList("select active from subscriptions.plans where code = ? for update", Boolean.class, code)
                .stream()
                .findFirst()
                .orElseThrow(() -> new SubscriptionRejectedException(Reason.PLAN_NOT_FOUND));
    }

    private static String reason(String reason) {
        String cleaned = reason == null ? "" : reason.strip();
        if (cleaned.length() < REASON_MIN || cleaned.length() > REASON_MAX) {
            throw new SubscriptionRejectedException(Reason.INVALID_PLAN_CHANGE);
        }
        return cleaned;
    }

    private void journal(
            String code,
            String action,
            Map<String, Object> before,
            Map<String, Object> after,
            String reason,
            UUID actor,
            Instant at) {
        jdbc.update(
                """
                insert into subscriptions.plan_changes
                    (id, plan_code, action, before, after, reason, actor_account_id, created_at)
                values (?, ?, ?, ?::jsonb, ?::jsonb, ?, ?, ?)
                """,
                Ids.next(),
                code,
                action,
                before == null ? null : json.writeValueAsString(before),
                json.writeValueAsString(after),
                reason,
                actor,
                Timestamp.from(at));
    }

    private AdminPlan view(String code, boolean active, Instant now) {
        return view(plans.find(code).orElseThrow(), active, now);
    }

    private AdminPlan view(Plans.Plan plan, boolean active, Instant now) {
        List<String> features = new ArrayList<>(plan.features());
        if (plan.csvImport() && !features.contains(PlanLimits.CSV_IMPORT)) {
            features.add(PlanLimits.CSV_IMPORT);
        }
        features.sort(null);
        List<AdminPlanPrice> prices = plans.currentAndUpcomingPrices(plan.code(), now).stream()
                .map(p -> new AdminPlanPrice(
                        p.currency(), p.amount(), p.validFrom(), p.validFrom().isAfter(now)))
                .toList();
        return new AdminPlan(
                plan.code(),
                plan.name(),
                active,
                plan.maxProducts(),
                plan.maxStaff(),
                plan.periodMonths(),
                features,
                prices);
    }
}
