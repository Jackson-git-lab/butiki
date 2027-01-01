package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.tenancy.PlanLimits;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Offres et prix de la plateforme : tables sans boutique, lues telles quelles. */
@Repository
class Plans {

    /** Offre appliquée à l'essai et proposée à l'ouverture d'une boutique. */
    static final String DEFAULT = "ESSENTIEL";

    /**
     * @param maxStaff {@code null} : pas de plafond
     */
    record Plan(
            String code,
            String name,
            int maxProducts,
            Integer maxStaff,
            int periodMonths,
            boolean csvImport,
            Set<String> features) {

        Plan {
            features = Set.copyOf(features);
        }

        Plan(String code, String name, int maxProducts, Integer maxStaff, int periodMonths) {
            this(code, name, maxProducts, maxStaff, periodMonths, false, Set.of());
        }

        /** Fonction incluse : listée dans le catalogue, ou import CSV porté par la colonne historique. */
        boolean includes(String feature) {
            return features.contains(feature) || (csvImport && PlanLimits.CSV_IMPORT.equals(feature));
        }
    }

    /** Prix d'une offre dans une devise, en unités mineures, à partir d'une date. */
    record Price(String currency, long amount, Instant validFrom) {}

    private static final RowMapper<Price> PRICE = (rs, row) -> new Price(
            rs.getString("currency").strip(),
            rs.getLong("amount"),
            rs.getTimestamp("valid_from").toInstant());

    private static final RowMapper<Plan> PLAN = (rs, row) -> new Plan(
            rs.getString("code"),
            rs.getString("name"),
            rs.getInt("max_products"),
            (Integer) rs.getObject("max_staff"),
            rs.getInt("period_months"),
            rs.getBoolean("csv_import"),
            Set.of());

    private final JdbcTemplate jdbc;

    Plans(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Plan> find(String code) {
        return jdbc
                .query(
                        "select code, name, max_products, max_staff, period_months, csv_import "
                                + "from subscriptions.plans where code = ?",
                        PLAN,
                        code)
                .stream()
                .findFirst()
                .map(p -> withFeatures(p, features(code)));
    }

    List<Plan> active() {
        List<Plan> plans = jdbc.query("""
                select code, name, max_products, max_staff, period_months, csv_import
                from subscriptions.plans where active order by max_products, code
                """, PLAN);
        return plans.stream().map(p -> withFeatures(p, features(p.code()))).toList();
    }

    /** Toutes les offres, proposées ou non. */
    List<Plan> all() {
        List<Plan> plans = jdbc.query("""
                select code, name, max_products, max_staff, period_months, csv_import
                from subscriptions.plans order by max_products, code
                """, PLAN);
        return plans.stream().map(p -> withFeatures(p, features(p.code()))).toList();
    }

    /** Codes des offres proposées à la vente. */
    Set<String> activeCodes() {
        return new HashSet<>(jdbc.queryForList("select code from subscriptions.plans where active", String.class));
    }

    /** Prix en vigueur à cette date et prix à venir, par devise puis par date. */
    List<Price> currentAndUpcomingPrices(String planCode, Instant at) {
        return jdbc.query("""
                select p.currency, p.amount, p.valid_from from subscriptions.plan_prices p
                where p.plan_code = ? and p.valid_from >= coalesce(
                    (select max(c.valid_from) from subscriptions.plan_prices c
                     where c.plan_code = p.plan_code and c.currency = p.currency and c.valid_from <= ?),
                    p.valid_from)
                order by p.currency, p.valid_from
                """, PRICE, planCode, Timestamp.from(at));
    }

    /** Premier prix qui prendra effet après cette date, dans cette devise. */
    Optional<Price> nextPrice(String planCode, String currency, Instant after) {
        return jdbc.query("""
                        select currency, amount, valid_from from subscriptions.plan_prices
                        where plan_code = ? and currency = ? and valid_from > ?
                        order by valid_from
                        limit 1
                        """, PRICE, planCode, currency, Timestamp.from(after)).stream()
                .findFirst();
    }

    /** Fonctions incluses dans l'offre, telles que le catalogue {@code plan_features} les décrit. */
    private Set<String> features(String code) {
        List<String> rows = jdbc.query(
                "select feature from subscriptions.plan_features where plan_code = ?",
                (rs, row) -> rs.getString("feature"),
                code);
        return new HashSet<>(rows);
    }

    private static Plan withFeatures(Plan p, Set<String> features) {
        return new Plan(p.code(), p.name(), p.maxProducts(), p.maxStaff(), p.periodMonths(), p.csvImport(), features);
    }

    /** Prix en vigueur à cette date, en unités mineures de la devise ; vide si l'offre n'a pas de prix dans cette devise. */
    Optional<Long> price(String planCode, String currency, Instant at) {
        return jdbc.queryForList("""
                        select amount from subscriptions.plan_prices
                        where plan_code = ? and currency = ? and valid_from <= ?
                        order by valid_from desc
                        limit 1
                        """, Long.class, planCode, currency, Timestamp.from(at)).stream()
                .findFirst();
    }
}
