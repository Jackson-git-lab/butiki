package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.shop.ShopRejectedException.Reason;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.MediaAddresses;
import ci.butiki.commerce.tenancy.PublicationGate;
import ci.butiki.commerce.tenancy.ShopContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Réglages de la boutique courante et réponses HTTP, sans base ni serveur. */
class ShopSettingsUnitTest {

    private final UUID shopId = UUID.randomUUID();
    private final ShopRepository shops = mock(ShopRepository.class);
    private final List<Object> events = new ArrayList<>();
    private final PublicationGate gate = mock(PublicationGate.class);
    private final ShopSettings settings =
            new ShopSettings(shops, events::add, gate, new MediaAddresses("https://img.butiki.ci/"));
    private final ShopController controller = new ShopController(shops, null, settings, new ShopReads(shops), null);
    private final Shop shop = new Shop(
            shopId, "chez-awa", "Chez Awa", ShopCategory.FOOD, ShopTemplate.GROCERY, Country.CI, UUID.randomUUID());

    private static final SellerLegalInfo LEGAL = new SellerLegalInfo(
            "Awa Koné", "Cocody Riviera 2, Abidjan", "awa@example.com", "+2250712345678", null, null, null, true);

    @BeforeEach
    void repository() {
        when(shops.findById(shopId)).thenReturn(Optional.of(shop));
        when(shops.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(gate.allowsPublication(shopId)).thenReturn(true);
    }

    @Test
    void publishingNeedsAnActiveSubscription() {
        when(gate.allowsPublication(shopId)).thenReturn(false);
        ShopContext.run(shopId, () -> {
            controller.changeLegal(shopId, LEGAL);

            assertThatThrownBy(() -> controller.publish(shopId))
                    .isInstanceOfSatisfying(
                            ShopRejectedException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.SUBSCRIPTION_REQUIRED));
            return null;
        });
    }

    @Test
    void legalInformationIsCheckedBeforeTheSubscription() {
        when(gate.allowsPublication(shopId)).thenReturn(false);
        ShopContext.run(shopId, () -> {
            assertThatThrownBy(() -> controller.publish(shopId))
                    .isInstanceOfSatisfying(
                            ShopRejectedException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.LEGAL_INCOMPLETE));
            return null;
        });
    }

    @Test
    void anOnlineShopStaysOnlineWhenRepublished() {
        ShopContext.run(shopId, () -> {
            controller.changeLegal(shopId, LEGAL);
            controller.publish(shopId);
            when(gate.allowsPublication(shopId)).thenReturn(false);

            assertThat(controller.publish(shopId).status()).isEqualTo(ShopStatus.PUBLISHED);
            return null;
        });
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
    void appearanceIsValidatedNormalizedAndRevised() {
        ShopContext.run(shopId, () -> {
            var theme = new ShopTheme(
                    null,
                    "#0F766E",
                    "https://img.butiki.ci/shops/" + shopId + "/media/y/v1/320.webp",
                    " ",
                    "Pagnes et bijoux faits main",
                    "Atelier à Cocody.",
                    new ShopTheme.Contact("+225 07 12 34 56 78", " Cocody ", null));

            ShopResponse saved = controller.changeTheme(shopId, new AppearanceRequest(ShopTemplate.FASHION, theme));

            assertThat(saved.template()).isEqualTo(ShopTemplate.FASHION);
            assertThat(saved.theme().revision()).isEqualTo(2);
            assertThat(saved.theme().primaryColor()).isEqualTo("#0f766e");
            assertThat(saved.theme().bannerUrl()).isNull();
            assertThat(saved.theme().contact().address()).isEqualTo("Cocody");
            assertThat(events)
                    .containsExactly(new ShopChanged(shopId), new ShopAppearanceChanged(shopId, "chez-awa", 2));

            ShopResponse again = controller.changeTheme(shopId, new AppearanceRequest(null, saved.theme()));
            assertThat(again.template()).isEqualTo(ShopTemplate.FASHION);
            assertThat(again.theme().revision())
                    .as("la révision envoyée est ignorée")
                    .isEqualTo(3);

            var bad = new ShopTheme(
                    1,
                    "rouge",
                    "javascript:alert(1)",
                    "data:image/png;base64,AAAA",
                    "x".repeat(121),
                    "x".repeat(4001),
                    new ShopTheme.Contact("abc", "x".repeat(201), "x".repeat(121)));
            assertThatThrownBy(() -> controller.changeTheme(shopId, new AppearanceRequest(null, bad)))
                    .isInstanceOfSatisfying(ShopRejectedException.class, e -> {
                        assertThat(e.reason()).isEqualTo(ShopRejectedException.Reason.INVALID_THEME);
                        assertThat(e.fields())
                                .containsExactly(
                                        "primaryColor",
                                        "logoUrl",
                                        "bannerUrl",
                                        "tagline",
                                        "about",
                                        "contact.phone",
                                        "contact.address",
                                        "contact.hours");
                        assertThat(new ShopErrors().rejected(e).getBody().getProperties())
                                .containsEntry("code", "theme.invalid");
                    });
            assertThat(shop.getTheme().revision()).as("rien n'a changé").isEqualTo(3);
            return null;
        });
    }

    @Test
    void onlyTheShopMediaCanBeAddedButStoredAddressesStay() {
        String external = "https://ailleurs.test/logo.png";
        shop.changeTheme(new ShopTheme("#0f766e", external));
        ShopContext.run(shopId, () -> {
            var kept = controller.changeTheme(shopId, new AppearanceRequest(null, new ShopTheme("#112233", external)));
            assertThat(kept.theme().logoUrl()).isEqualTo(external);

            var otherShop = "https://img.butiki.ci/shops/" + UUID.randomUUID() + "/media/y/v1/320.webp";
            var foreign = new ShopTheme(1, "#112233", "https://ailleurs.test/autre.png", otherShop, null, null, null);
            assertThatThrownBy(() -> controller.changeTheme(shopId, new AppearanceRequest(null, foreign)))
                    .isInstanceOfSatisfying(
                            ShopRejectedException.class,
                            e -> assertThat(e.fields()).containsExactly("logoUrl", "bannerUrl"));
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
