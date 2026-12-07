package ci.butiki.identity.google;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class ReturnPathsTest {

    @ParameterizedTest
    @ValueSource(strings = {"/", "/commandes", "/produits?page=2", "/bienvenue#etape-2"})
    void keepsPathsOfOurSite(String path) {
        assertThat(ReturnPaths.sanitize(path)).isEqualTo(path);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(
            strings = {
                "",
                "https://faux-butiki.com",
                "//faux-butiki.com",
                "/\\faux-butiki.com",
                "commandes",
                "/a\r\nSet-Cookie: x=1",
                "javascript:alert(1)",
                "/page avec espaces"
            })
    void replacesAnythingElseByHome(String path) {
        assertThat(ReturnPaths.sanitize(path)).isEqualTo("/");
    }
}
