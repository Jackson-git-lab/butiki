package ci.butiki.commerce.catalog;

import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopLifecycle;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Efface le commentaire et l'empreinte d'adresse des signalements : un an après la décision, un an après leur envoi s'ils
 * n'ont jamais été traités, et à l'effacement des données d'une boutique fermée. Le motif, le produit et la décision
 * restent. Sûr à rejouer.
 */
@Component
class ReportRetention implements ShopLifecycle {

    private static final Logger LOG = LoggerFactory.getLogger(ReportRetention.class);
    private static final String ERASE = "update catalog.product_reports set comment = null, ip_fingerprint = null"
            + " where shop_id = ? and (comment is not null or ip_fingerprint is not null)";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final ReportProperties properties;
    private final Clock clock;

    ReportRetention(JdbcTemplate jdbc, TransactionTemplate transactions, ReportProperties properties, Clock clock) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(
            fixedDelayString = "${butiki.reports.retention-interval:24h}",
            initialDelayString = "${butiki.reports.retention-interval:24h}")
    void run() {
        Instant cutoff = clock.instant()
                .atZone(ZoneOffset.UTC)
                .minus(properties.retention())
                .toInstant();
        Timestamp before = Timestamp.from(cutoff);
        List<UUID> shops = transactions.execute(tx -> {
            jdbc.queryForObject("select set_config('app.platform_read', 'on', true)", String.class);
            return jdbc.queryForList(
                    "select distinct shop_id from catalog.product_reports where coalesce(decided_at, created_at) < ?"
                            + " and (comment is not null or ip_fingerprint is not null)",
                    UUID.class,
                    before);
        });
        for (UUID shopId : shops) {
            try {
                ShopContext.run(
                        shopId,
                        () -> transactions.execute(tx ->
                                jdbc.update(ERASE + " and coalesce(decided_at, created_at) < ?", shopId, before)));
            } catch (RuntimeException e) {
                // Une boutique en échec ne bloque pas les autres ; elle sera reprise au prochain passage.
                LOG.warn("Signalements de la boutique {} non effacés : {}", shopId, e.toString());
            }
        }
    }

    /** Toujours appelé dans la boutique concernée. */
    @Override
    public boolean purge(UUID shopId) {
        transactions.execute(tx -> jdbc.update(ERASE, shopId));
        return true;
    }
}
