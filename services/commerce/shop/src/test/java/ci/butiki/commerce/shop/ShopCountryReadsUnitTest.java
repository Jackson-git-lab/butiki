package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.UnknownShopException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Pays d'une boutique, sans base ni cache. */
class ShopCountryReadsUnitTest {

    private final UUID shopId = UUID.randomUUID();
    private final ShopRepository shops = mock(ShopRepository.class);
    private final ShopCountryReads countries = new ShopCountryReads(shops);

    @Test
    void readsTheCountryInTheContextOfTheShop() {
        Shop shop = new Shop(
                shopId, "chez-awa", "Chez Awa", ShopCategory.FOOD, ShopTemplate.GROCERY, Country.GN, UUID.randomUUID());
        when(shops.findById(shopId)).thenAnswer(call -> {
            assertThat(ShopContext.require()).isEqualTo(shopId);
            return Optional.of(shop);
        });

        assertThat(countries.of(shopId)).isEqualTo(Country.GN);
        assertThat(ShopContext.current()).isEmpty();
    }

    @Test
    void anUnknownShopIsAnError() {
        when(shops.findById(shopId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> countries.of(shopId))
                .isInstanceOf(UnknownShopException.class)
                .hasMessageContaining(shopId.toString());
    }
}
