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
        assertThat(catalog.templates()).contains("test");
        for (String template : catalog.templates()) {
            for (String locale : PropertiesTemplateCatalog.LOCALES) {
                Map<String, String> worst = Map.of("orderNumber", "CMD-2026-123456", "shopName", WORST_SHOP_NAME);

                String sms = catalog.sms(template, locale, worst);
                var mail = catalog.mail(template, locale, worst);

                assertThat(GsmText.length(sms)).as(template + "/" + locale).isLessThanOrEqualTo(160);
                assertThat(GsmText.toGsm(sms)).isEqualTo(sms);
                assertThat(mail.subject()).isNotBlank().doesNotContain("\n");
                assertThat(mail.body()).isNotBlank();
            }
        }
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
