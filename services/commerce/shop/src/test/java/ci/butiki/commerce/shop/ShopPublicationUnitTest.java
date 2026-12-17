package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.commerce.tenancy.Country;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ShopPublicationUnitTest {

    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");

    private final Shop shop = new Shop(
            UUID.randomUUID(),
            "chez-awa",
            "Chez Awa",
            ShopCategory.FOOD,
            ShopTemplate.GROCERY,
            Country.CI,
            UUID.randomUUID());

    private static SellerLegalInfo complete() {
        return new SellerLegalInfo(
                " Awa Koné ",
                "Cocody Riviera 2, Abidjan",
                "Awa@Example.com",
                "+225 07 12 34 56 78",
                "",
                null,
                null,
                true);
    }

    @Test
    void cannotBePublishedWithoutLegalInformation() {
        assertThatThrownBy(() -> shop.publish(NOW))
                .isInstanceOfSatisfying(
                        ShopRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(ShopRejectedException.Reason.LEGAL_INCOMPLETE));
        assertThat(shop.getStatus()).isEqualTo(ShopStatus.DRAFT);
    }

    @Test
    void legalInformationIsNormalizedThenAllowsPublishing() {
        shop.changeLegal(complete());

        assertThat(shop.getLegal()).hasValueSatisfying(legal -> {
            assertThat(legal.sellerName()).isEqualTo("Awa Koné");
            assertThat(legal.email()).isEqualTo("awa@example.com");
            assertThat(legal.phone()).isEqualTo("+2250712345678");
            assertThat(legal.rccm()).as("champ facultatif vide").isNull();
        });

        shop.publish(NOW);
        assertThat(shop.getStatus()).isEqualTo(ShopStatus.PUBLISHED);
        assertThat(shop.getPublishedAt()).hasValue(NOW);

        shop.publish(NOW.plusSeconds(60));
        assertThat(shop.getPublishedAt()).as("republier ne change rien").hasValue(NOW);

        shop.unpublish();
        assertThat(shop.getStatus()).isEqualTo(ShopStatus.DRAFT);
    }

    @Test
    void refusesIncompleteLegalInformationAndSaysWhichFields() {
        var info = new SellerLegalInfo("A", "", "pas-un-email", "0712345678", null, null, null, false);

        assertThatThrownBy(() -> shop.changeLegal(info)).isInstanceOfSatisfying(ShopRejectedException.class, e -> {
            assertThat(e.reason()).isEqualTo(ShopRejectedException.Reason.INVALID_LEGAL);
            assertThat(e.fields()).containsExactly("sellerName", "address", "email", "phone");
        });
        assertThat(shop.getLegal()).isEmpty();
    }

    @Test
    void pausingKeepsTheStatusAndResumingClearsIt() {
        shop.changeLegal(complete());
        shop.publish(NOW);

        shop.pause(NOW);
        shop.pause(NOW.plusSeconds(60));

        assertThat(shop.isPaused()).isTrue();
        assertThat(shop.getStatus()).as("la pause est orthogonale au statut").isEqualTo(ShopStatus.PUBLISHED);

        shop.resume();
        assertThat(shop.isPaused()).isFalse();
    }
}
