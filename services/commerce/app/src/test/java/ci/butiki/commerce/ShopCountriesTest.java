package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import ci.butiki.commerce.shop.Shop;
import ci.butiki.commerce.shop.ShopCategory;
import ci.butiki.commerce.shop.ShopRepository;
import ci.butiki.commerce.shop.ShopTemplate;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopCountries;
import ci.butiki.commerce.tenancy.UnknownShopException;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Pays d'une boutique, avec la Row-Level Security de PostgreSQL et le cache dans Valkey. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ShopCountriesTest {

    @Autowired
    ShopCountries countries;

    @Autowired
    ShopRepository shops;

    @Autowired
    RedisCacheManager caches;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Test
    void isReadWithoutCurrentShopAndThenCached() {
        UUID shopId = create(Country.GN);

        assertThat(countries.of(shopId)).isEqualTo(Country.GN);

        // Le cache s'écrit en arrière-plan : la valeur arrive juste après l'appel.
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(cached(shopId)).isEqualTo(Country.GN));
        assertThat(countries.of(shopId)).isEqualTo(Country.GN);
        assertThat(ShopContext.current()).isEmpty();
    }

    @Test
    void isReadInsideATransactionOfTheShop() {
        UUID shopId = create(Country.SN);
        var tx = new TransactionTemplate(transactionManager);

        Country country = ShopContext.run(shopId, () -> tx.execute(status -> countries.of(shopId)));

        assertThat(country).isEqualTo(Country.SN);
    }

    @Test
    void isNotReadInsideTheTransactionOfAnotherShop() {
        UUID shopA = create(Country.CI);
        UUID shopB = create(Country.SN);
        var tx = new TransactionTemplate(transactionManager);

        assertThatThrownBy(() -> ShopContext.run(shopA, () -> tx.execute(status -> countries.of(shopB))))
                .isInstanceOf(IllegalStateException.class);
        assertThat(cached(shopB)).isNull();
    }

    @Test
    void anUnknownShopIsAnErrorAndIsNotCached() {
        UUID unknown = Ids.next();

        assertThatThrownBy(() -> countries.of(unknown)).isInstanceOf(UnknownShopException.class);

        assertThat(caches.getCache("shop.country").get(unknown.toString())).isNull();
    }

    private Country cached(UUID shopId) {
        return caches.getCache("shop.country").get(shopId.toString(), Country.class);
    }

    private UUID create(Country country) {
        UUID id = Ids.next();
        String slug = "pays-" + UUID.randomUUID().toString().substring(0, 8);
        ShopContext.run(
                id,
                () -> shops.saveAndFlush(new Shop(
                        id, slug, "Chez Awa", ShopCategory.FOOD, ShopTemplate.GROCERY, country, UUID.randomUUID())));
        return id;
    }
}
