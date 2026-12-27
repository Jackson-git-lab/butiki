package ci.butiki.commerce.tenancy;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Contrôle {@code contracts/privacy-rules.json} : forme, pays couverts et ouverture des pays. */
class PrivacyRulesTest {

    private static final Path CONTRACTS = Path.of("..", "..", "..", "contracts");

    /**
     * Exception temporaire : ce pays est déjà ouvert alors qu'aucun juriste n'a validé ses règles. À retirer avant le
     * lancement ; le test échoue dès que l'exception ne sert plus.
     */
    private static final Set<String> OPEN_BEFORE_REVIEW = Set.of("CI");

    private final JsonNode rules = read("privacy-rules.json");
    private final JsonNode countries = read("countries.json");
    private final JsonNode entrySchema = read("privacy-rules.schema.json").get("items");

    @Test
    void hasOneEntryPerCountryInTheSameOrder() {
        assertThat(codes(rules)).containsExactlyElementsOf(codes(countries));
    }

    @Test
    void entriesFollowTheSchema() {
        JsonNode properties = entrySchema.get("properties");
        for (JsonNode entry : rules) {
            String code = entry.get("code").asString();
            assertThat(entry.propertyNames()).as(code).containsExactlyInAnyOrderElementsOf(properties.propertyNames());
            for (String name : properties.propertyNames()) {
                assertMatches(entry.get(name), properties.get(name), code + "." + name);
            }
            if (!entry.get("reviewedOn").isNull()) {
                LocalDate.parse(entry.get("reviewedOn").asString());
                for (String name : entrySchema.get("then").get("properties").propertyNames()) {
                    assertThat(entry.get(name).isNull()).as(code + "." + name).isFalse();
                }
            }
        }
    }

    @Test
    void noCountryIsOpenWithoutLegalReview() {
        assertThat(openWithoutReview(countries, rules)).containsExactlyInAnyOrderElementsOf(OPEN_BEFORE_REVIEW);
    }

    @Test
    void detectsACountryOpenedWithoutLegalReview() {
        JsonMapper mapper = JsonMapper.builder().build();
        JsonNode opened = mapper.readTree("""
                [{"code":"AA","open":true},{"code":"BB","open":true},{"code":"CC","open":false}]
                """);
        JsonNode reviews = mapper.readTree("""
                [{"code":"AA","reviewedOn":null},{"code":"BB","reviewedOn":"2000-01-01"},{"code":"CC","reviewedOn":null}]
                """);

        assertThat(openWithoutReview(opened, reviews)).containsExactly("AA");
    }

    private static List<String> openWithoutReview(JsonNode countries, JsonNode rules) {
        Set<String> reviewed = Set.copyOf(rules.valueStream()
                .filter(rule -> !rule.get("reviewedOn").isNull())
                .map(rule -> rule.get("code").asString())
                .toList());
        return countries
                .valueStream()
                .filter(country -> country.get("open").asBoolean())
                .map(country -> country.get("code").asString())
                .filter(code -> !reviewed.contains(code))
                .toList();
    }

    /** Les mots-clés du schéma employés par ce référentiel : type, minLength, pattern et minimum. */
    private static void assertMatches(JsonNode value, JsonNode schema, String field) {
        JsonNode type = schema.get("type");
        List<String> types =
                type.isArray() ? type.valueStream().map(JsonNode::asString).toList() : List.of(type.asString());
        String actual =
                value.isNull() ? "null" : value.isIntegralNumber() ? "integer" : value.isString() ? "string" : "?";
        assertThat(types).as(field).contains(actual);
        if (value.isString()) {
            assertThat(value.asString().length())
                    .as(field)
                    .isGreaterThanOrEqualTo(schema.path("minLength").asInt(0));
            if (schema.has("pattern")) {
                assertThat(value.asString())
                        .as(field)
                        .containsPattern(Pattern.compile(schema.get("pattern").asString()));
            }
        }
        if (value.isIntegralNumber()) {
            assertThat(value.asInt())
                    .as(field)
                    .isGreaterThanOrEqualTo(schema.path("minimum").asInt(0));
        }
    }

    private static List<String> codes(JsonNode entries) {
        return entries.valueStream().map(entry -> entry.get("code").asString()).toList();
    }

    private static JsonNode read(String file) {
        try {
            return JsonMapper.builder().build().readTree(Files.readString(CONTRACTS.resolve(file)));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
