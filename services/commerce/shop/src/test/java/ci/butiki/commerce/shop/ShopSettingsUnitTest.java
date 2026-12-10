package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.tenancy.ShopContext;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Réglages de la boutique courante et réponses HTTP, sans base ni serveur. */
class ShopSettingsUnitTest {

    private final UUID shopId = UUID.randomUUID();
    private final ShopRepository shops = mock(ShopRepository.class);
    private final ShopSettings settings = new ShopSettings(shops);
    private final ShopController controller = new ShopController(shops, null, settings);
    private final Shop shop =
            new Shop(shopId, "chez-awa", "Chez Awa", ShopCategory.FOOD, ShopTemplate.GROCERY, UUID.randomUUID());

    private static final SellerLegalInfo LEGAL = new SellerLegalInfo(
            "Awa Koné", "Cocody Riviera 2, Abidjan", "awa@example.com", "+2250712345678", null, null, null, true);

    @BeforeEach
    void repository() {
        when(shops.findById(shopId)).thenReturn(Optional.of(shop));
        when(shops.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void legalThenPublishThenUnpublish() {
        ShopContext.run(shopId, () -> {
            assertThat(controller.legal(shopId).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

            ShopResponse saved = controller.changeLegal(shopId, LEGAL);
            assertThat(saved.legalComplete()).isTrue();
            assertThat(controller.legal(shopId).getBody()).isEqualTo(LEGAL);

            assertThat(controller.publish(shopId).status()).isEqualTo(ShopStatus.PUBLISHED);
            assertThat(controller.unpublish(shopId).status()).isEqualTo(ShopStatus.DRAFT);
            return null;
        });
    }

    @Test
    void unknownShopIsNotFound() {
        UUID other = UUID.randomUUID();
        ShopContext.run(other, () -> {
            assertThat(controller.legal(other).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThatThrownBy(settings::publish).isInstanceOf(ShopSettings.ShopNotFoundException.class);
            assertThat(new ShopErrors()
                            .notFound(new ShopSettings.ShopNotFoundException())
                            .getStatusCode())
                    .isEqualTo(HttpStatus.NOT_FOUND);
            return null;
        });
    }

    @Test
    void refusalsBecomeProblems() {
        var invalid = new ShopErrors().rejected(ShopRejectedException.invalidLegal(java.util.List.of("email")));
        assertThat(invalid.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(invalid.getBody().getProperties()).containsEntry("code", "legal.invalid");
        assertThat(invalid.getBody().getProperties()).containsEntry("fields", java.util.List.of("email"));

        var incomplete =
                new ShopErrors().rejected(new ShopRejectedException(ShopRejectedException.Reason.LEGAL_INCOMPLETE));
        assertThat(incomplete.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(incomplete.getBody().getProperties()).containsEntry("code", "shop.legal-incomplete");
    }
}
