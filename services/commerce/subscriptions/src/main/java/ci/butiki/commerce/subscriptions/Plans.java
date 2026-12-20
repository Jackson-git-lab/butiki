package ci.butiki.commerce.subscriptions;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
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
    record Plan(String code, String name, int maxProducts, Integer maxStaff, int periodMonths, boolean csvImport) {

        Plan(String code, String name, int maxProducts, Integer maxStaff, int periodMonths) {
            this(code, name, maxProducts, maxStaff, periodMonths, false);
        }
    }

    private static final RowMapper<Plan> PLAN = (rs, row) -> new Plan(
            rs.getString("code"),
            rs.getString("name"),
            rs.getInt("max_products"),
            (Integer) rs.getObject("max_staff"),
            rs.getInt("period_months"),
            rs.getBoolean("csv_import"));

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
                .findFirst();
    }

    List<Plan> active() {
        return jdbc.query("""
                select code, name, max_products, max_staff, period_months, csv_import
                from subscriptions.plans where active order by max_products, code
                """, PLAN);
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
