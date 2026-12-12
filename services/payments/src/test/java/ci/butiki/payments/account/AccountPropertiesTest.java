package ci.butiki.payments.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class AccountPropertiesTest {

    /** La devise attendue est celle du référentiel commun des pays, pour chacun. */
    @Test
    void acceptsTheCurrencyOfEveryCountryOfTheReferential() throws Exception {
        JsonNode countries = JsonMapper.builder()
                .build()
                .readTree(Files.readString(Path.of("..", "..", "contracts", "countries.json")));
        assertThat(countries).isNotEmpty();
        for (JsonNode country : countries) {
            var properties = properties(
                    country.get("code").asString(), country.get("currency").asString());
            assertThat(properties.online()).hasSize(1);
        }
    }

    @Test
    void refusesAnotherCurrencyAtStartup() {
        assertThatThrownBy(() -> properties("CM", "XOF"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("butiki.payments.online.CM.currency")
                .hasMessageContaining("XAF");
    }

    private static AccountProperties properties(String code, String currency) {
        return new AccountProperties(
                Map.of(code, new AccountProperties.Country("catalogue", currency)),
                URI.create("http://localhost:8082"),
                null);
    }
}
