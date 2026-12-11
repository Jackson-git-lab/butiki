package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import ci.butiki.commerce.shop.Shop;
import ci.butiki.commerce.shop.ShopCategory;
import ci.butiki.commerce.shop.ShopRepository;
import ci.butiki.commerce.shop.ShopSlug;
import ci.butiki.commerce.shop.ShopSlugRepository;
import ci.butiki.commerce.shop.ShopTemplate;
import ci.butiki.commerce.shop.ShopTheme;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.NoShopSelectedException;
import ci.butiki.commerce.tenancy.ShopContext;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** La boutique A ne lit jamais les données de la boutique B : par Hibernate, et même sans lui. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ShopIsolationTest {

    @Autowired
    ShopRepository shops;

    @Autowired
    ShopSlugRepository slugs;

    @Autowired
    EntityManager em;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactionManager;

    TransactionTemplate tx;
    UUID shopA;
    UUID shopB;

    @BeforeEach
    void createTwoShops() {
        tx = new TransactionTemplate(transactionManager);
        shopA = create("boutique-a-" + suffix());
        shopB = create("boutique-b-" + suffix());
    }

    @Test
    void aShopOnlySeesItself() {
        ShopContext.run(shopA, () -> {
            assertThat(shops.findById(shopA)).isPresent();
            assertThat(shops.findById(shopB)).isEmpty();
            assertThat(shops.findAll()).extracting(Shop::getId).containsExactly(shopA);
            assertThat(shops.count()).isEqualTo(1);
        });
    }

    @Test
    void theHibernateFilterAppliesToHandWrittenQueries() {
        List<UUID> ids = ShopContext.run(
                shopA,
                () -> tx.execute(status ->
                        em.createQuery("select s.id from Shop s", UUID.class).getResultList()));

        assertThat(ids).containsExactly(shopA);
    }

    @Test
    void readingAShopTableWithoutCurrentShopIsAnError() {
        Throwable error = catchThrowable(() -> shops.findAll());

        assertThat(NestedExceptionUtils.getMostSpecificCause(error)).isInstanceOf(NoShopSelectedException.class);
    }

    @Test
    void theDatabaseFiltersEvenWithoutHibernate() {
        // SQL écrit à la main, sans filtre Hibernate : seule la Row-Level Security protège.
        String sql = "select count(*) from shop.shops where id in (?, ?)";

        Long withoutShop = tx.execute(status -> jdbc.queryForObject(sql, Long.class, shopA, shopB));
        Long asShopA = ShopContext.run(
                shopA,
                () -> tx.execute(status -> {
                    return jdbc.queryForObject(sql, Long.class, shopA, shopB);
                }));

        assertThat(withoutShop).isZero();
        assertThat(asShopA).isEqualTo(1);
    }

    @Test
    void aShopCannotWriteIntoAnother() {
        Throwable error = catchThrowable(() -> ShopContext.run(
                shopA,
                () -> tx.executeWithoutResult(status -> {
                    // La ligne de B est invisible : rien n'est modifié, sans erreur.
                    jdbc.update("update shop.shops set name = 'Piratée' where id = ?", shopB);
                    // Une insertion pour une autre boutique, elle, est refusée par la base.
                    jdbc.update(
                            "insert into shop.shops (id, slug, name, category, template, owner_account_id)"
                                    + " values (?, ?, 'Intruse', 'OTHER', 'GENERAL', ?)",
                            Ids.next(),
                            "intruse-" + suffix(),
                            UUID.randomUUID());
                })));

        assertThat(NestedExceptionUtils.getMostSpecificCause(error))
                .hasMessageContaining("violates row-level security policy");

        String name =
                ShopContext.run(shopB, () -> shops.findById(shopB).orElseThrow().getName());
        assertThat(name).isEqualTo("Boutique");
    }

    @Test
    void theSlugDirectoryIsReadableWithoutShop() {
        String slug =
                ShopContext.run(shopA, () -> shops.findById(shopA).orElseThrow().getSlug());

        assertThat(slugs.findById(slug)).map(ShopSlug::getShopId).contains(shopA);
    }

    @Test
    void theThemeIsStoredAsJson() {
        ShopContext.run(
                shopA,
                () -> tx.executeWithoutResult(status -> shops.findById(shopA)
                        .orElseThrow()
                        .changeTheme(new ShopTheme("#0f766e", "https://cdn.butiki.ci/logo.webp"))));

        ShopTheme theme =
                ShopContext.run(shopA, () -> shops.findById(shopA).orElseThrow().getTheme());
        String json = ShopContext.run(
                shopA,
                () -> tx.execute(status -> {
                    return jdbc.queryForObject(
                            "select theme->>'primaryColor' from shop.shops where id = ?", String.class, shopA);
                }));

        assertThat(theme).isEqualTo(new ShopTheme("#0f766e", "https://cdn.butiki.ci/logo.webp"));
        assertThat(json).isEqualTo("#0f766e");
    }

    private UUID create(String slug) {
        UUID id = Ids.next();
        ShopContext.run(
                id,
                () -> tx.executeWithoutResult(status -> {
                    shops.save(new Shop(
                            id,
                            slug,
                            "Boutique",
                            ShopCategory.CRAFTS,
                            ShopTemplate.GENERAL,
                            Country.CI,
                            UUID.randomUUID()));
                    shops.flush();
                    slugs.save(new ShopSlug(slug, id));
                }));
        return id;
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
