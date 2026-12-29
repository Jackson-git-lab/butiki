package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.tenancy.ShopContext;
import io.swagger.v3.oas.annotations.media.Schema;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Abonnement et factures d'une boutique, pour l'export des données de son propriétaire. */
@Service
public class OwnedSubscriptions {

    @Schema(name = "ExportedSubscription")
    public record Plan(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String planCode,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String status,

            Instant trialEndsAt,
            Instant currentPeriodStart,
            Instant currentPeriodEnd) {}

    /** @param buyerName acheteur tel qu'il figure sur la facture, avec son téléphone et son e-mail */
    @Schema(name = "ExportedInvoice")
    public record Invoice(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String number,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant issuedAt,

            Instant periodStart,
            Instant periodEnd,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long totalAmount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String currency,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String buyerName,

            String buyerPhone,
            String buyerEmail) {}

    private final SubscriptionStore store;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate readOnly;
    private final JsonMapper json = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    OwnedSubscriptions(SubscriptionStore store, JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.store = store;
        this.jdbc = jdbc;
        this.readOnly = new TransactionTemplate(transactionManager);
        this.readOnly.setReadOnly(true);
    }

    public Optional<Plan> planOf(UUID shopId) {
        return ShopContext.run(
                shopId,
                () -> readOnly.execute(tx -> store.find(shopId)
                        .map(s -> new Plan(
                                s.planCode,
                                s.status.name(),
                                s.trialEndsAt,
                                s.currentPeriodStart,
                                s.currentPeriodEnd))));
    }

    /** Les plus récentes d'abord. */
    public List<Invoice> invoicesOf(UUID shopId) {
        return ShopContext.run(
                shopId,
                () -> readOnly.execute(tx -> jdbc.query(
                        "select number, issued_at, period_start, period_end, total_amount, currency, buyer::text as"
                                + " buyer from subscriptions.invoices where shop_id = ? order by issued_at desc",
                        (rs, row) -> invoice(rs),
                        shopId)));
    }

    private Invoice invoice(ResultSet rs) throws SQLException {
        InvoiceDocument.Buyer buyer = json.readValue(rs.getString("buyer"), InvoiceDocument.Buyer.class);
        return new Invoice(
                rs.getString("number"),
                instant(rs, "issued_at"),
                instant(rs, "period_start"),
                instant(rs, "period_end"),
                rs.getLong("total_amount"),
                rs.getString("currency"),
                buyer.name(),
                buyer.phone(),
                buyer.email());
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
