package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.commerce.tenancy.ShopContext;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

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

    @Autowired
    TransactionTemplate transactions;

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

    /** La lecture d'une personne à travers les boutiques ne montre que ses lignes, et ne permet pas d'écrire. */
    @Test
    void theSubjectSettingsOnlyOpenItsOwnRowsForReading() {
        UUID account = UUID.randomUUID();
        String phone = "+22507" + ThreadLocalRandom.current().nextLong(10_000_000L, 99_999_999L);
        String email = "sujet-" + account + "@example.com";
        UUID byAccount = insertOrder(UUID.randomUUID(), account, "+2250100000001");
        UUID byPhone = insertOrder(UUID.randomUUID(), null, phone);
        insertOrder(UUID.randomUUID(), UUID.randomUUID(), "+2250100000002");
        UUID customer = insertCustomer(UUID.randomUUID(), email);
        insertCustomer(UUID.randomUUID(), "autre-" + account + "@example.com");

        assertThat(asSubject(account, phone, email, "select id from orders.orders"))
                .containsExactlyInAnyOrder(byAccount, byPhone);
        assertThat(asSubject(account, "", "", "select id from orders.orders")).containsExactly(byAccount);
        assertThat(asSubject(account, phone, email, "select id from orders.shop_customers"))
                .containsExactly(customer);
        UUID blocked = insertBlockedPhone(UUID.randomUUID(), phone);
        insertBlockedPhone(UUID.randomUUID(), "+2250100000003");
        assertThat(asSubject(account, phone, email, "select id from orders.blocked_phones"))
                .containsExactly(blocked);
        assertThat(asSubject(account, phone, email, "delete from orders.blocked_phones returning id"))
                .isEmpty();
        // Les lignes, adresses et liens restent fermés : ils se lisent dans la boutique.
        assertThat(asSubject(account, phone, email, "select order_id from orders.order_lines"))
                .isEmpty();
        assertThat(asSubject(account, phone, email, "update orders.orders set customer_name = 'x' returning id"))
                .isEmpty();
        assertThat(asSubject(account, phone, email, "delete from orders.shop_customers returning id"))
                .isEmpty();
        assertThat(jdbc.queryForList("select id from orders.orders", UUID.class))
                .isEmpty();
    }

    /** La lecture de toutes les boutiques par le support ne permet ni d'écrire ni de changer son journal. */
    @Test
    void theSupportReadOpensOrdersForReadingOnly() {
        UUID order = insertOrder(UUID.randomUUID(), null, "+2250100000004");
        jdbc.update(
                "insert into orders.support_access_log (id, actor_account_id, action, search_fingerprint)"
                        + " values (?, ?, 'SEARCH', 'empreinte')",
                UUID.randomUUID(),
                UUID.randomUUID());

        assertThat(asPlatform("select id from orders.orders")).contains(order);
        assertThat(asPlatform("update orders.orders set customer_name = 'x' returning id"))
                .isEmpty();
        assertThat(asPlatform("delete from orders.orders returning id")).isEmpty();
        assertThat(asPlatform("select order_id from orders.order_lines")).isEmpty();
        assertThat(asPlatform("select id from orders.support_access_log")).isNotEmpty();
        assertThat(asPlatform("update orders.support_access_log set action = 'SEARCH' returning id"))
                .isEmpty();
        assertThat(asPlatform("delete from orders.support_access_log returning id"))
                .isEmpty();
        assertThat(jdbc.queryForList("select id from orders.support_access_log", UUID.class))
                .isEmpty();
    }

    /** La file de modération lit toutes les boutiques sans pouvoir écrire ; le journal ne se modifie pas. */
    @Test
    void theModerationReadOpensReportsForReadingOnly() {
        UUID shopId = UUID.randomUUID();
        UUID report = UUID.randomUUID();
        inShop(shopId, () -> {
            jdbc.update(
                    "insert into catalog.product_reports (shop_id, id, reason, source) values (?, ?, 'OTHER', 'CUSTOMER')",
                    shopId,
                    report);
            jdbc.update(
                    "insert into catalog.product_moderation_log (shop_id, id, action, reason, actor_account_id)"
                            + " values (?, ?, 'DISMISS', 'Motif', ?)",
                    shopId,
                    UUID.randomUUID(),
                    UUID.randomUUID());
        });

        assertThat(asPlatform("select id from catalog.product_reports")).contains(report);
        assertThat(asPlatform("update catalog.product_reports set comment = 'x' returning id"))
                .isEmpty();
        assertThat(asPlatform("delete from catalog.product_reports returning id"))
                .isEmpty();
        assertThat(jdbc.queryForList("select id from catalog.product_reports", UUID.class))
                .isEmpty();
        assertThatThrownBy(() ->
                        inShop(shopId, () -> jdbc.update("update catalog.product_moderation_log set reason = 'Autre'")))
                .hasMessageContaining("ajout seul");
    }

    /** Le journal de l'équipe relit ceux des boutiques sans pouvoir y écrire. */
    @Test
    void theAuditReadOpensShopJournalsForReadingOnly() {
        UUID shopId = UUID.randomUUID();
        UUID entry = UUID.randomUUID();
        inShop(
                shopId,
                () -> jdbc.update(
                        "insert into shop.closure_log (id, shop_id, action) values (?, ?, 'PURGED')", entry, shopId));

        assertThat(asPlatform("select id from shop.closure_log")).contains(entry);
        assertThat(asPlatform("update shop.closure_log set reason = 'Autre' returning id"))
                .isEmpty();
        assertThat(asPlatform("delete from shop.closure_log returning id")).isEmpty();
        assertThat(jdbc.queryForList("select id from shop.closure_log", UUID.class))
                .isEmpty();
    }

    private List<UUID> asPlatform(String sql) {
        return transactions.execute(tx -> {
            jdbc.queryForObject("select set_config('app.platform_read', 'on', true)", String.class);
            return jdbc.queryForList(sql, UUID.class);
        });
    }

    private List<UUID> asSubject(UUID account, String phone, String email, String sql) {
        return transactions.execute(tx -> {
            jdbc.queryForList(
                    "select set_config('app.subject_account', ?, true), set_config('app.subject_phone', ?, true),"
                            + " set_config('app.subject_email', ?, true)",
                    account.toString(),
                    phone,
                    email);
            return jdbc.queryForList(sql, UUID.class);
        });
    }

    private UUID insertBlockedPhone(UUID shopId, String phone) {
        UUID id = UUID.randomUUID();
        inShop(
                shopId,
                () -> jdbc.update(
                        "insert into orders.blocked_phones (shop_id, id, phone) values (?, ?, ?)", shopId, id, phone));
        return id;
    }

    private UUID insertOrder(UUID shopId, UUID accountId, String phone) {
        UUID id = UUID.randomUUID();
        inShop(shopId, () -> {
            jdbc.update(
                    "insert into orders.orders (shop_id, id, number, status, payment_method, customer_account_id,"
                            + " customer_phone, subtotal_amount, total_amount, payable_amount, currency)"
                            + " values (?, ?, '1', 'PENDING_PAYMENT', 'CASH_ON_DELIVERY', ?, ?, 100, 100, 100, 'XOF')",
                    shopId,
                    id,
                    accountId,
                    phone);
            jdbc.update(
                    "insert into orders.order_lines (shop_id, order_id, position, product_id, product_name, quantity,"
                            + " unit_price_amount) values (?, ?, 0, ?, 'Pagne', 1, 100)",
                    shopId,
                    id,
                    UUID.randomUUID());
        });
        return id;
    }

    private UUID insertCustomer(UUID shopId, String email) {
        UUID id = UUID.randomUUID();
        inShop(
                shopId,
                () -> jdbc.update(
                        "insert into orders.shop_customers (shop_id, id, email, currency) values (?, ?, ?, 'XOF')",
                        shopId,
                        id,
                        email));
        return id;
    }

    private void inShop(UUID shopId, Runnable work) {
        ShopContext.run(shopId, () -> transactions.executeWithoutResult(tx -> work.run()));
    }
}
