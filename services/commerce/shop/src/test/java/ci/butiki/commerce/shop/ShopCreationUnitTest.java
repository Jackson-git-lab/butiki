package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.shop.ShopRejectedException.Reason;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopCreated;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;

/** Règles de création, sans base : les tests d'intégration du module app vérifient le reste. */
class ShopCreationUnitTest {

    private final ShopRepository shops = mock(ShopRepository.class);
    private final ShopSlugRepository slugs = mock(ShopSlugRepository.class);
    private final ShopOwners owners = mock(ShopOwners.class);
    private final List<Object> events = new ArrayList<>();
    private final ShopCreation creation =
            new ShopCreation(shops, slugs, owners, events::add, mock(PlatformTransactionManager.class));
    private final UUID account = UUID.randomUUID();

    @BeforeEach
    void saveReturnsTheShop() {
        when(shops.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void announcesTheNewShopToTheOtherModules() {
        Shop shop = creation.create(account, request("Chez Awa", "chez-awa", null));

        assertThat(events).containsExactly(new ShopCreated(shop.getId(), account, Country.CI));
    }

    @Test
    void createsTheShopForItsOwnIdThenAsksIdentity() {
        AtomicReference<UUID> currentDuringSave = new AtomicReference<>();
        when(shops.saveAndFlush(any())).thenAnswer(call -> {
            currentDuringSave.set(ShopContext.require());
            return call.getArgument(0);
        });

        Shop shop = creation.create(account, request("  Chez Awa ", "chez-awa", "#0F766E"));

        assertThat(shop.getName()).isEqualTo("Chez Awa");
        assertThat(shop.getOwnerAccountId()).isEqualTo(account);
        assertThat(shop.getStatus()).isEqualTo(ShopStatus.DRAFT);
        assertThat(shop.getTheme().primaryColor()).isEqualTo("#0f766e");
        assertThat(currentDuringSave.get()).isEqualTo(shop.getId());
        assertThat(ShopContext.current()).isEmpty();
        var order = inOrder(shops, slugs, owners);
        order.verify(shops).saveAndFlush(any());
        order.verify(slugs).saveAndFlush(any());
        order.verify(owners).claim(shop.getId());
    }

    @Test
    void theCountryIsKeptFromTheRequest() {
        Shop shop = creation.create(account, request("Chez Awa", "chez-awa", null));

        assertThat(shop.getCountry()).isEqualTo(Country.CI);
        var response = ShopResponse.of(shop);
        assertThat(response.country()).isEqualTo("CI");
        assertThat(response.currency()).isEqualTo("XOF");
        assertThat(response.locale()).isEqualTo("fr");
    }

    @Test
    void refusesAnUnknownOrClosedCountry() {
        for (String code : new String[] {"XX", "ci", "", "SN", "UG"}) {
            assertRejected(
                    new CreateShopRequest("Chez Awa", "chez-awa", ShopCategory.FOOD, ShopTemplate.FASHION, code, null),
                    Reason.UNAVAILABLE_COUNTRY);
        }
        verify(shops, never()).saveAndFlush(any());
    }

    @Test
    void keepsTheDefaultThemeWithoutColor() {
        Shop shop = creation.create(account, request("Chez Awa", "chez-awa", null));

        assertThat(shop.getTheme()).isEqualTo(ShopTheme.DEFAULT);
    }

    @Test
    void refusesBadRequestsBeforeWriting() {
        assertRejected(request("A", "chez-awa", null), Reason.INVALID_NAME);
        assertRejected(request("x".repeat(61), "chez-awa", null), Reason.INVALID_NAME);
        assertRejected(request(null, "chez-awa", null), Reason.INVALID_NAME);
        assertRejected(request("Chez Awa", "chez-awa", "vert"), Reason.INVALID_COLOR);
        assertRejected(request("Chez Awa", "Chez-Awa", null), Reason.INVALID_SLUG);
        assertRejected(request("Chez Awa", "admin", null), Reason.RESERVED_SLUG);
        assertRejected(
                new CreateShopRequest("Chez Awa", "chez-awa", null, ShopTemplate.FASHION, "CI", null),
                Reason.INCOMPLETE);
        assertRejected(
                new CreateShopRequest("Chez Awa", "chez-awa", ShopCategory.FOOD, ShopTemplate.FASHION, null, null),
                Reason.INCOMPLETE);

        when(slugs.existsById("prise")).thenReturn(true);
        assertRejected(request("Chez Awa", "prise", null), Reason.SLUG_TAKEN);

        verify(shops, never()).saveAndFlush(any());
        verify(owners, never()).claim(any());
    }

    @Test
    void anAddressTakenAtTheSameMomentIsReportedAsTaken() {
        when(shops.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uq_shops_slug"));

        assertRejected(request("Chez Awa", "chez-awa", null), Reason.SLUG_TAKEN);
        verify(owners, never()).claim(any());
    }

    @Test
    void tellsWhyAnAddressIsNotAvailable() {
        when(slugs.existsById("prise")).thenReturn(true);

        assertThat(creation.availability("libre")).isEqualTo(new SlugAvailability("libre", true, null));
        assertThat(creation.availability("prise").reason()).isEqualTo(SlugAvailability.Reason.TAKEN);
        assertThat(creation.availability("www").reason()).isEqualTo(SlugAvailability.Reason.RESERVED);
        assertThat(creation.availability("a").reason()).isEqualTo(SlugAvailability.Reason.INVALID);
    }

    @Test
    void everyRefusalHasAStableCode() {
        var errors = new ShopErrors();
        for (Reason reason : Reason.values()) {
            var response = errors.rejected(new ShopRejectedException(reason));
            assertThat(response.getBody().getProperties()).containsKey("code");
            assertThat(response.getStatusCode())
                    .isIn(HttpStatus.BAD_REQUEST, HttpStatus.CONFLICT, HttpStatus.NOT_FOUND);
        }
    }

    private void assertRejected(CreateShopRequest request, Reason reason) {
        assertThatThrownBy(() -> creation.create(account, request))
                .isInstanceOfSatisfying(
                        ShopRejectedException.class, e -> assertThat(e.reason()).isEqualTo(reason));
    }

    private static CreateShopRequest request(String name, String slug, String color) {
        return new CreateShopRequest(name, slug, ShopCategory.FASHION_BEAUTY, ShopTemplate.FASHION, "CI", color);
    }
}
