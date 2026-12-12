package ci.butiki.notifications.template;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TrackingLinksTest {

    private static final UUID SHOP = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID ORDER = UUID.fromString("00000000-0000-0000-0000-000000000002");

    private final TrackingLinks links = new TrackingLinks("{slug}.butiki.ci/s/{code}", "cle-de-test");

    /** Même exemple que dans Commerce : les deux services doivent calculer le même code. */
    @Test
    void theCodeIsTheOneCommerceComputes() {
        assertThat(links.code(SHOP, ORDER)).isEqualTo("2y2UrlunwBAe");
        assertThat(links.link(SHOP, ORDER, "chez-awa")).isEqualTo("chez-awa.butiki.ci/s/2y2UrlunwBAe");
    }

    @Test
    void theLinkIsAddedOnlyWhenTheMessageNamesAnOrder() {
        var catalog = new TrackingLinkCatalog(new PropertiesTemplateCatalog(), links);
        var vars = Map.of(
                "shopName", "Chez Awa",
                "orderNumber", "1049",
                "shopId", SHOP.toString(),
                "orderId", ORDER.toString(),
                "shopSlug", "chez-awa");

        assertThat(catalog.sms("order-preparing", "fr", vars)).endsWith("chez-awa.butiki.ci/s/2y2UrlunwBAe");
        assertThat(catalog.sms("test", "fr", Map.of("orderNumber", "1", "shopName", "Chez Awa")))
                .isEqualTo("Butiki : commande 1 chez Chez Awa.");
        assertThat(catalog.mail("test", "fr", vars).body()).contains("1049");
    }
}
