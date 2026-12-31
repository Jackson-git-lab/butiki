package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.shop.Slugs.Problem;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SlugsTest {

    @ParameterizedTest
    @ValueSource(strings = {"chez-awa", "abc", "boutique-2", "a1b", "maquis-de-la-lagune-cocody-angre-7eme-t"})
    void acceptsSimpleAddresses(String slug) {
        assertThat(Slugs.check(slug)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "ab",
                "-awa",
                "awa-",
                "chez--awa",
                "Chez-Awa",
                "chez awa",
                "chez_awa",
                "café",
                "a.b",
                "abcdefghij-abcdefghij-abcdefghij-abcdefghij"
            })
    void refusesMalformedAddresses(String slug) {
        assertThat(Slugs.check(slug)).contains(Problem.INVALID);
    }

    @ParameterizedTest
    @ValueSource(strings = {"www", "api", "admin", "media", "pro", "butiki", "paiement", "wave", "orange-money"})
    void refusesReservedAddresses(String slug) {
        assertThat(Slugs.check(slug)).contains(Problem.RESERVED);
    }

    @org.junit.jupiter.api.Test
    void refusesNull() {
        assertThat(Slugs.check(null)).contains(Problem.INVALID);
    }
}
