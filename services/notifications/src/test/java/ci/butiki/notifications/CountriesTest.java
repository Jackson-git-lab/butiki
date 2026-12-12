package ci.butiki.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class CountriesTest {

    private static final Path REFERENTIAL = Path.of("..", "..", "contracts", "countries.json");

    @Test
    void languagesMatchTheSharedReferential() throws Exception {
        Map<String, String> expected = new HashMap<>();
        for (JsonNode country : JsonMapper.builder().build().readTree(Files.readString(REFERENTIAL))) {
            expected.put(country.get("code").asString(), country.get("language").asString());
        }

        assertThat(Countries.LANGUAGES).isEqualTo(expected);
    }

    @Test
    void languageFollowsTheDialCode() {
        assertThat(Countries.languageOf("+2250712345678")).isEqualTo("fr");
        assertThat(Countries.languageOf("+221771234567")).isEqualTo("fr");
        assertThat(Countries.languageOf("+256772123456")).isEqualTo("en");
        assertThat(Countries.languageOf("+22023456789")).isEqualTo("en");
    }

    @Test
    void uncoveredOrUnreadableNumberFallsBackToFrench() {
        assertThat(Countries.languageOf("+14155552671")).isEqualTo("fr");
        assertThat(Countries.languageOf("pas un numéro")).isEqualTo("fr");
        assertThat(Countries.regionOf("+2250712345678")).contains("CI");
        assertThat(Countries.regionOf("0712345678")).isEmpty();
        assertThat(Countries.covers("CI")).isTrue();
        assertThat(Countries.covers("FR")).isFalse();
    }
}
