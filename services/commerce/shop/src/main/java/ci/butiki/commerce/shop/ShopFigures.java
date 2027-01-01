package ci.butiki.commerce.shop;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Les chiffres des boutiques pour le tableau de bord de l'administration, toutes boutiques confondues. */
@Service
public class ShopFigures {

    @Schema(name = "AdminShopCount")
    public record ShopCount(
            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Code ISO du pays")
            String country,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Statut de publication")
            String status,

            @Schema(requiredMode = RequiredMode.REQUIRED) long count) {}

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final IdentityVerifications verifications;

    ShopFigures(JdbcTemplate jdbc, TransactionTemplate transactions, IdentityVerifications verifications) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.verifications = verifications;
    }

    public List<ShopCount> byCountryAndStatus() {
        return transactions.execute(tx -> {
            jdbc.queryForObject("select set_config('app.platform_read', 'on', true)", String.class);
            return jdbc.query(
                    "select country, status, count(*) from shop.shops group by country, status order by country, status",
                    (rs, row) -> new ShopCount(rs.getString(1).strip(), rs.getString(2), rs.getLong(3)));
        });
    }

    /** Vendeurs dont le nom affiché attend une confirmation de l'équipe. */
    public long verificationsToReview() {
        return verifications.list(VerificationState.NAME_TO_REVIEW, 1, 0).total();
    }
}
