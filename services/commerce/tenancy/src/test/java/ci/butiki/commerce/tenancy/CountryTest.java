package ci.butiki.commerce.tenancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Currency;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class CountryTest {

    private static final Path REFERENTIAL = Path.of("..", "..", "..", "contracts", "countries.json");

    private final JsonNode referential = JsonMapper.builder().build().readTree(Files.readString(REFERENTIAL));

    CountryTest() throws Exception {}

    @Test
    void enumMatchesSharedReferential() {
        List<String> codes =
                referential.valueStream().map(c -> c.get("code").asString()).toList();
        assertThat(Arrays.stream(Country.values()).map(Country::code)).containsExactlyElementsOf(codes);

        for (JsonNode entry : referential) {
            Country country = Country.of(entry.get("code").asString());
            assertThat(country.displayName()).isEqualTo(entry.get("name").asString());
            assertThat(country.dialCode()).isEqualTo(entry.get("dial").asString());
            assertThat(country.currency().getCurrencyCode())
                    .isEqualTo(entry.get("currency").asString());
            assertThat(country.currencyExponent())
                    .isEqualTo(entry.get("currencyExponent").asInt());
            assertThat(country.language().getLanguage())
                    .isEqualTo(entry.get("language").asString());
            assertThat(country.timeZone().getId())
                    .isEqualTo(entry.get("timeZone").asString());
            assertThat(country.open()).isEqualTo(entry.get("open").asBoolean());
        }
    }

    /** La référence est l'ISO 4217 du fichier JSON ; ce test signale un JDK dont les données divergent. */
    @Test
    void exponentMatchesJdkCurrencyData() {
        for (Country country : Country.values()) {
            Currency currency = country.currency();
            assertThat(currency.getDefaultFractionDigits())
                    .as(currency.getCurrencyCode())
                    .isEqualTo(country.currencyExponent());
        }
    }

    @Test
    void onlyIvoryCoastIsOpenForNow() {
        assertThat(Arrays.stream(Country.values()).filter(Country::open)).containsExactly(Country.CI);
    }

    @Test
    void rejectsUnknownCode() {
        assertThat(Country.of("SN")).isEqualTo(Country.SN);
        assertThatThrownBy(() -> Country.of("FR")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Country.of("sn")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Country.of(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
