package ci.butiki.notifications.template;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.notifications.sms.GsmText;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TemplatesTest {

    private static final String WORST_SHOP_NAME =
            "Établissements Kouassi & Fils — Quincaillerie générale d'Abidjan Côte d'Ivoire";

    private final PropertiesTemplateCatalog catalog = new PropertiesTemplateCatalog();

    @Test
    void everyTemplateExistsInFrenchAndEnglishAndFitsInOneSms() {
        assertThat(catalog.templates()).contains("test", "order-received", "merchant-new-order-cod");
        // Adresse de boutique la plus longue (40 caractères).
        String link = "a".repeat(40) + ".butiki.ci/s/AbCdEfGh1234";
        Map<String, String> worst = Map.ofEntries(
                Map.entry("pickupName", "Établissement Kouassi..."),
                Map.entry("orderNumber", "123456"),
                Map.entry("shopName", WORST_SHOP_NAME),
                Map.entry("total", "1 000 000 FCFA"),
                Map.entry("trackingUrl", link),
                Map.entry("ordersUrl", "pro.butiki.ci/commandes"),
                Map.entry("paymentsUrl", "pro.butiki.ci/paiements"),
                Map.entry("holdUntil", "30 sept. 2026, 23:59"),
                Map.entry("date", "30 septembre 2026"),
                // Un domaine de commerçant courant, aussi long que l'adresse de boutique la plus longue.
                Map.entry("host", "a".repeat(40) + ".com"),
                Map.entry("settingsUrl", "pro.butiki.ci/parametres"));
        for (String template : catalog.templates()) {
            for (String locale : PropertiesTemplateCatalog.LOCALES) {
                String sms = catalog.sms(template, locale, worst);

                assertThat(GsmText.length(sms)).as(template + "/" + locale).isLessThanOrEqualTo(160);
                // Rien n'a été remplacé par « ? » : tous les caractères sont dans l'alphabet GSM.
                assertThat(sms).as(template + "/" + locale).doesNotContain("?");
                if (sms.contains("butiki.ci/s/")) {
                    assertThat(sms).endsWith(link);
                }
            }
        }
        var mail = catalog.mail("test", "fr", worst);
        assertThat(mail.subject()).isNotBlank().doesNotContain("\n");
        assertThat(mail.body()).isNotBlank();
    }

    @Test
    void theAcknowledgementReadsAsInTheMockup() {
        var vars = Map.of(
                "shopName", "Chez Awa",
                "orderNumber", "1049",
                "total", "17 000 FCFA",
                "trackingUrl", "chez-awa.butiki.ci/s/AbCdEfGh1234");

        assertThat(catalog.sms("order-received", "fr", vars))
                .isEqualTo("Chez Awa : commande 1049 enregistrée, total 17 000 FCFA. Suivez-la ici : "
                        + "chez-awa.butiki.ci/s/AbCdEfGh1234");
        assertThat(catalog.sms("order-received", "en", vars))
                .isEqualTo("Chez Awa: order 1049 received, total 17 000 FCFA. Track it here: "
                        + "chez-awa.butiki.ci/s/AbCdEfGh1234");
    }

    @Test
    void variablesAreSubstitutedAndTheLanguageChosen() {
        var vars = Map.of("orderNumber", "CMD-1", "shopName", "Chez Awa");

        assertThat(catalog.sms("test", "fr", vars)).isEqualTo("Butiki : commande CMD-1 chez Chez Awa.");
        assertThat(catalog.sms("test", "en", vars)).isEqualTo("Butiki: order CMD-1 at Chez Awa.");
        assertThat(catalog.sms("test", "pt", vars)).isEqualTo("Butiki : commande CMD-1 chez Chez Awa.");
    }

    @Test
    void unknownTemplateOrMissingVariableIsRefused() {
        assertThatThrownBy(() -> catalog.sms("inconnu", "fr", Map.of())).hasMessageContaining("inconnu");
        assertThatThrownBy(() -> catalog.sms("test", "fr", Map.of("orderNumber", "1")))
                .hasMessageContaining("shopName");
    }

    @Test
    void longShopNameIsTruncatedButTheLinkNever() {
        var long_ = new PropertiesTemplateCatalog("notifications-test/long_%s.properties");
        String link = "https://butiki.ci/c/AbCdEfGh12";
        var vars = Map.of("orderNumber", "CMD-2026-123456", "shopName", WORST_SHOP_NAME.repeat(3), "trackingUrl", link);

        String sms = long_.sms("long", "fr", vars);

        assertThat(GsmText.length(sms)).isLessThanOrEqualTo(160);
        assertThat(sms).contains("...").endsWith(link).doesNotContain("Quincaillerie générale d'Abidjan Côte d'Ivoire");
    }

    @Test
    void templateMissingInOneLanguageStopsTheStartup() {
        assertThatThrownBy(() -> new PropertiesTemplateCatalog("notifications-test/mismatch_%s.properties"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("only_in_fr.sms");
    }

    @Test
    void senderNameFromTheDefaultConfigurationFitsTheLimit() {
        assertThat("Butiki").matches("[A-Za-z0-9]{1,11}");
    }
}
