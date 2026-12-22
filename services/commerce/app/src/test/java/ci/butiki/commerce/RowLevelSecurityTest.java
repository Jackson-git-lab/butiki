package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Garde-fou pour les prochaines tables : toute table de Commerce qui porte {@code shop_id} (et la table des
 * boutiques) doit avoir la Row-Level Security activée, forcée, et au moins une politique.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RowLevelSecurityTest {

    /**
     * Tables sans Row-Level Security, assumées comme telles : lues pour toutes les boutiques par le relais outbox
     * ou par l'expiration des réservations ; {@code subscriptions.subscriptions} est parcourue par la tâche planifiée pour
     * toutes les boutiques, tout comme {@code subscriptions.invoice_pdf_backlog} (factures dont le PDF reste à ranger) ;
     * {@code orders.order_tracking} est lue par l'empreinte du jeton de suivi,
     * avant de connaître la boutique (elle ne contient aucune donnée de la commande).
     */
    private static final List<String> SHARED_TABLES = List.of(
            "shop.shop_slugs",
            "catalog.outbox_events",
            "orders.outbox_events",
            "orders.order_tracking",
            "catalog.stock_reservations",
            "subscriptions.subscriptions",
            "subscriptions.invoice_pdf_backlog",
            "subscriptions.outbox_events",
            "shop.outbox_events");

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void everyShopTableIsProtectedByRowLevelSecurity() {
        List<String> unprotected = jdbc.queryForList("""
                select n.nspname || '.' || c.relname
                from pg_class c
                join pg_namespace n on n.oid = c.relnamespace
                where c.relkind = 'r'
                  and n.nspname in ('shop', 'catalog', 'media', 'orders', 'subscriptions')
                  and (exists (select 1 from pg_attribute a
                               where a.attrelid = c.oid and a.attname = 'shop_id' and not a.attisdropped)
                       or (n.nspname, c.relname) = ('shop', 'shops'))
                  and not (c.relrowsecurity
                           and c.relforcerowsecurity
                           and exists (select 1 from pg_policy p where p.polrelid = c.oid))
                order by 1
                """, String.class);

        assertThat(unprotected).isSubsetOf(SHARED_TABLES);
    }
}
