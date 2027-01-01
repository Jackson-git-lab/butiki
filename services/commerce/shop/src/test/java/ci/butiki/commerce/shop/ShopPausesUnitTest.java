package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ShopPausesUnitTest {

    private static final Instant NOW = Instant.parse("2026-12-17T08:00:00Z");

    private final UUID shopId = UUID.randomUUID();
    private final ShopRepository shops = mock(ShopRepository.class);
    private final List<Object> events = new ArrayList<>();
    private final ShopPauses pauses = new ShopPauses(shops, events::add);
    private final Shop shop = new Shop(
            shopId, "chez-awa", "Chez Awa", ShopCategory.FOOD, ShopTemplate.GROCERY, Country.CI, UUID.randomUUID());

    @BeforeEach
    void repository() {
        when(shops.findById(shopId)).thenReturn(Optional.of(shop));
        when(shops.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void pausingAndResumingTellTheVitrine() {
        ShopContext.run(shopId, () -> {
            pauses.pause(shopId, NOW);
            assertThat(shop.isPaused()).isTrue();

            pauses.resume(shopId);
            assertThat(shop.isPaused()).isFalse();
        });

        assertThat(events).containsExactly(new ShopChanged(shopId), new ShopChanged(shopId));
    }

    @Test
    void refusesAnotherShopThanTheCurrentOne() {
        ShopContext.run(
                UUID.randomUUID(),
                () -> assertThatThrownBy(() -> pauses.pause(shopId, NOW)).isInstanceOf(IllegalStateException.class));
    }

    @Test
    void aPausedShopIsNotShownAsPublished() {
        shop.changeLegal(new SellerLegalInfo(
                "Awa Koné", "Cocody Riviera 2, Abidjan", "awa@example.com", "+2250712345678", null, null, null, true));
        shop.publish(NOW);
        var online = PublicShopResponse.of(ShopResponse.of(shop), null, false, null);
        shop.pause(NOW);
        var response = ShopResponse.of(shop);

        var publicView = PublicShopResponse.of(response, null, false, null);

        assertThat(online.published()).isTrue();
        assertThat(response.paused()).isTrue();
        assertThat(publicView.paused()).isTrue();
        assertThat(publicView.published()).isFalse();
    }
}
