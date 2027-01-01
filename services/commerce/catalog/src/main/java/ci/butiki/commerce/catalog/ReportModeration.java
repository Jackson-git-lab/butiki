package ci.butiki.commerce.catalog;

import ci.butiki.commerce.catalog.ReportRejectedException.Reason;
import ci.butiki.commerce.catalog.ReportViews.Decision;
import ci.butiki.commerce.catalog.ReportViews.Report;
import ci.butiki.commerce.catalog.ReportViews.ReportPage;
import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Traitement des signalements par l'équipe. La liste lit toutes les boutiques, en lecture seule, par la politique
 * {@code app.platform_read} ; chaque décision se prend dans la boutique concernée et s'écrit au journal dans la même
 * transaction.
 */
@Service
class ReportModeration {

    private static final String COLUMNS = "select shop_id, id, product_id, reason, comment, source, matched_word,"
            + " status, created_at, decided_at from catalog.product_reports";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final ProductRepository products;
    private final ProductCatalog catalog;
    private final ShopDirectory directory;
    private final Clock clock;

    ReportModeration(
            JdbcTemplate jdbc,
            TransactionTemplate transactions,
            ProductRepository products,
            ProductCatalog catalog,
            ShopDirectory directory,
            Clock clock) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.products = products;
        this.catalog = catalog;
        this.directory = directory;
        this.clock = clock;
    }

    /** Les signalements d'un statut, les plus récents d'abord. */
    ReportPage list(ReportStatus status, int limit, int offset) {
        long[] total = new long[1];
        List<Report> rows = transactions.execute(tx -> {
            platformRead();
            Long count = jdbc.queryForObject(
                    "select count(*) from catalog.product_reports where status = ?", Long.class, status.name());
            total[0] = count == null ? 0 : count;
            return jdbc.query(
                    COLUMNS + " where status = ? order by created_at desc, id desc limit ? offset ?",
                    (rs, row) -> row(rs),
                    status.name(),
                    limit,
                    offset);
        });
        return new ReportPage(described(rows), total[0], limit, offset);
    }

    /**
     * Classe le signalement ou le retient. Retenu, un produit est retiré de la vente et ses autres signalements ouverts
     * sont clos avec lui.
     */
    Report decide(UUID reportId, Decision decision, String reason, UUID actor) {
        String cleaned = cleaned(reason);
        if (decision == null) {
            throw new ReportRejectedException(Reason.INVALID_DECISION);
        }
        UUID shopId = shopOf(reportId);
        inShop(shopId, () -> {
            Report report = lock(reportId);
            if (report.status() != ReportStatus.OPEN) {
                throw new ReportRejectedException(Reason.ALREADY_DECIDED);
            }
            boolean upheld = decision == Decision.UPHOLD;
            String status = (upheld ? ReportStatus.UPHELD : ReportStatus.DISMISSED).name();
            Timestamp at = Timestamp.from(clock.instant());
            if (upheld && report.productId() != null) {
                catalog.remove(report.productId(), cleaned);
                jdbc.update(
                        "update catalog.product_reports set status = ?, decided_at = ?"
                                + " where shop_id = ? and product_id = ? and status = 'OPEN'",
                        status,
                        at,
                        shopId,
                        report.productId());
            } else {
                jdbc.update(
                        "update catalog.product_reports set status = ?, decided_at = ? where shop_id = ? and id = ?",
                        status,
                        at,
                        shopId,
                        reportId);
            }
            log(shopId, report.productId(), reportId, decision.name(), cleaned, actor, at);
            return null;
        });
        return one(shopId, reportId);
    }

    /** Lève le retrait d'un produit, qui reste en brouillon. */
    void restore(UUID shopId, UUID productId, String reason, UUID actor) {
        String cleaned = cleaned(reason);
        inShop(shopId, () -> {
            if (products.findById(new ShopScopedId(shopId, productId)).isEmpty()) {
                throw new ReportRejectedException(Reason.NOT_FOUND);
            }
            if (!catalog.restore(productId)) {
                throw new ReportRejectedException(Reason.NOT_REMOVED);
            }
            log(shopId, productId, null, "RESTORE", cleaned, actor, Timestamp.from(clock.instant()));
            return null;
        });
    }

    /** Efface à la demande le commentaire et l'empreinte d'un signalement, sans attendre le délai. */
    Report erase(UUID reportId, String reason, UUID actor) {
        String cleaned = cleaned(reason);
        UUID shopId = shopOf(reportId);
        inShop(shopId, () -> {
            Report report = lock(reportId);
            jdbc.update(
                    "update catalog.product_reports set comment = null, ip_fingerprint = null"
                            + " where shop_id = ? and id = ?",
                    shopId,
                    reportId);
            log(shopId, report.productId(), reportId, "ERASE", cleaned, actor, Timestamp.from(clock.instant()));
            return null;
        });
        return one(shopId, reportId);
    }

    private Report one(UUID shopId, UUID reportId) {
        Report report = inShop(shopId, () -> lock(reportId));
        return described(List.of(report)).getFirst();
    }

    /** Ajoute le nom de la boutique, le produit et le motif de la décision, lus dans chaque boutique. */
    private List<Report> described(List<Report> rows) {
        Map<UUID, List<Report>> byShop = new HashMap<>();
        rows.forEach(
                r -> byShop.computeIfAbsent(r.shopId(), id -> new ArrayList<>()).add(r));
        Map<UUID, Report> described = new HashMap<>();
        byShop.forEach((shopId, reports) -> {
            String name = directory.nameOf(shopId).orElse(null);
            String slug = directory.slugOf(shopId).orElse(null);
            inShop(shopId, () -> {
                for (Report r : reports) {
                    Product product = r.productId() == null
                            ? null
                            : products.findById(new ShopScopedId(shopId, r.productId()))
                                    .orElse(null);
                    described.put(
                            r.id(),
                            new Report(
                                    r.id(),
                                    shopId,
                                    name,
                                    slug,
                                    r.productId(),
                                    product == null ? null : product.getName(),
                                    product == null ? null : product.getModerationStatus(),
                                    r.reason(),
                                    r.comment(),
                                    r.source(),
                                    r.matchedWord(),
                                    r.status(),
                                    r.createdAt(),
                                    r.decidedAt(),
                                    decisionReason(shopId, r)));
                }
                return null;
            });
        });
        return rows.stream().map(r -> described.get(r.id())).toList();
    }

    /** Un signalement clos avec un autre du même produit porte le motif de cette décision. */
    private String decisionReason(UUID shopId, Report report) {
        if (report.status() == ReportStatus.OPEN) {
            return null;
        }
        return jdbc
                .queryForList(
                        """
                        select reason from catalog.product_moderation_log
                        where shop_id = ? and action in ('DISMISS', 'UPHOLD')
                            and (report_id = ? or (product_id = ? and created_at = ?))
                        order by created_at desc limit 1
                        """, String.class, shopId, report.id(), report.productId(), Timestamp.from(report.decidedAt()))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private UUID shopOf(UUID reportId) {
        return transactions
                .execute(tx -> {
                    platformRead();
                    return jdbc.queryForList(
                            "select shop_id from catalog.product_reports where id = ?", UUID.class, reportId);
                })
                .stream()
                .findFirst()
                .orElseThrow(() -> new ReportRejectedException(Reason.NOT_FOUND));
    }

    /** La ligne verrouillée jusqu'à la fin de la transaction. */
    private Report lock(UUID reportId) {
        return jdbc
                .query(
                        COLUMNS + " where shop_id = ? and id = ? for update",
                        (rs, row) -> row(rs),
                        ShopContext.require(),
                        reportId)
                .stream()
                .findFirst()
                .orElseThrow(() -> new ReportRejectedException(Reason.NOT_FOUND));
    }

    private void log(
            UUID shopId, UUID productId, UUID reportId, String action, String reason, UUID actor, Timestamp at) {
        jdbc.update("""
                insert into catalog.product_moderation_log
                    (shop_id, id, product_id, report_id, action, reason, actor_account_id, created_at)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                """, shopId, Ids.next(), productId, reportId, action, reason, actor, at);
    }

    private void platformRead() {
        jdbc.queryForObject("select set_config('app.platform_read', 'on', true)", String.class);
    }

    private <T> T inShop(UUID shopId, Supplier<T> work) {
        return ShopContext.run(shopId, () -> transactions.execute(tx -> work.get()));
    }

    private static String cleaned(String reason) {
        String cleaned = reason == null ? "" : reason.strip();
        if (cleaned.length() < 3 || cleaned.length() > 500) {
            throw new ReportRejectedException(Reason.INVALID_DECISION);
        }
        return cleaned;
    }

    private static Report row(ResultSet rs) throws SQLException {
        Timestamp decidedAt = rs.getTimestamp("decided_at");
        Instant decided = decidedAt == null ? null : decidedAt.toInstant();
        return new Report(
                rs.getObject("id", UUID.class),
                rs.getObject("shop_id", UUID.class),
                null,
                null,
                rs.getObject("product_id", UUID.class),
                null,
                null,
                ReportReason.valueOf(rs.getString("reason")),
                rs.getString("comment"),
                ReportSource.valueOf(rs.getString("source")),
                rs.getString("matched_word"),
                ReportStatus.valueOf(rs.getString("status")),
                rs.getTimestamp("created_at").toInstant(),
                decided,
                null);
    }
}
