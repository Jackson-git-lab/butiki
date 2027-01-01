package ci.butiki.commerce.subscriptions;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Les abonnements de toutes les boutiques pour le tableau de bord de l'administration. */
@Service
public class SubscriptionFigures {

    @Schema(name = "AdminSubscriptionCount")
    public record SubscriptionCount(
            @Schema(requiredMode = RequiredMode.REQUIRED) String status,
            @Schema(requiredMode = RequiredMode.REQUIRED) long count) {}

    private final JdbcTemplate jdbc;

    SubscriptionFigures(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** La table des abonnements n'a pas de Row-Level Security : la tâche planifiée la parcourt déjà en entier. */
    public List<SubscriptionCount> byStatus() {
        return jdbc.query(
                "select status, count(*) from subscriptions.subscriptions group by status order by status",
                (rs, row) -> new SubscriptionCount(rs.getString(1), rs.getLong(2)));
    }
}
