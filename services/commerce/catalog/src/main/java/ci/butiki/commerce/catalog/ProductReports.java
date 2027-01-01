package ci.butiki.commerce.catalog;

import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.IpFingerprints;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Signalements envoyés depuis la vitrine, sans compte. Rien n'est dit à l'appelant de ce qu'ils deviennent, et un
 * signalement ne retire rien à lui seul.
 */
@Service
class ProductReports {

    private final ShopDirectory directory;
    private final ProductRepository products;
    private final ReportLimiter limiter;
    private final IpFingerprints fingerprints;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    ProductReports(
            ShopDirectory directory,
            ProductRepository products,
            ReportLimiter limiter,
            IpFingerprints fingerprints,
            JdbcTemplate jdbc,
            TransactionTemplate transactions) {
        this.directory = directory;
        this.products = products;
        this.limiter = limiter;
        this.fingerprints = fingerprints;
        this.jdbc = jdbc;
        this.transactions = transactions;
    }

    /**
     * Enregistre le signalement, sauf adresse au-delà de sa limite, boutique hors ligne, produit pas en vente ou
     * signalement identique encore ouvert.
     *
     * @param productId le produit visé, ou {@code null} pour la boutique
     * @param comment déjà nettoyé ; {@code null} : aucun
     */
    void submit(String slug, UUID productId, ReportReason reason, String comment, String ip) {
        // Préfixe : l'empreinte d'un signalement ne se rapproche pas de celle d'une commande.
        String fingerprint = fingerprints.of("report:" + ip);
        if (!limiter.allows(fingerprint)) {
            return;
        }
        UUID shopId = directory.publishedShopId(slug).orElse(null);
        if (shopId == null) {
            return;
        }
        ShopContext.run(
                shopId,
                () -> transactions.execute(tx -> {
                    if (productId != null
                            && products.findById(new ShopScopedId(shopId, productId))
                                    .filter(product -> product.getStatus() == ProductStatus.ACTIVE)
                                    .isEmpty()) {
                        return 0;
                    }
                    return jdbc.update(
                            """
                            insert into catalog.product_reports
                                (shop_id, id, product_id, reason, comment, source, ip_fingerprint)
                            select ?, ?, ?::uuid, ?, ?, 'CUSTOMER', ?
                            where not exists (
                                select 1 from catalog.product_reports
                                where shop_id = ? and product_id is not distinct from ?::uuid
                                    and ip_fingerprint = ? and status = 'OPEN')
                            """,
                            shopId,
                            Ids.next(),
                            productId == null ? null : productId.toString(),
                            reason.name(),
                            comment,
                            fingerprint,
                            shopId,
                            productId == null ? null : productId.toString(),
                            fingerprint);
                }));
    }
}
