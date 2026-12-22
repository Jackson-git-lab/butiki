package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ImageUrlsTest {

    private static final ImportImageProperties DEFAULTS = ImportImageProperties.defaults();

    private static ImportImageProperties with(boolean allowHttp, List<String> domains) {
        var d = DEFAULTS;
        return new ImportImageProperties(
                true,
                allowHttp,
                domains,
                d.maxBytes(),
                Duration.ofSeconds(1),
                Duration.ofSeconds(1),
                Duration.ofSeconds(2),
                d.maxRedirects(),
                d.maxPerProduct(),
                d.maxPerImport(),
                d.concurrency(),
                d.ports());
    }

    private static String code(String url, ImportImageProperties properties) {
        return ((ImageFailure) catchFailure(url, properties)).code();
    }

    private static Throwable catchFailure(String url, ImportImageProperties properties) {
        try {
            ImageUrls.parse(url, properties);
        } catch (ImageFailure e) {
            return e;
        }
        throw new AssertionError("adresse acceptée : " + url);
    }

    @Test
    void readsAPublicHttpsAddress() {
        var target = ImageUrls.parse("HTTPS://Cdn.Exemple.TEST./photos/a%20b.jpg?v=2#x", DEFAULTS);

        assertThat(target.https()).isTrue();
        assertThat(target.host()).isEqualTo("cdn.exemple.test");
        assertThat(target.port()).isEqualTo(443);
        assertThat(target.path()).isEqualTo("/photos/a%20b.jpg?v=2");
        assertThat(target.hostHeader()).isEqualTo("cdn.exemple.test");
    }

    @Test
    void defaultsToHttpsOnly() {
        assertThat(code("http://exemple.test/a.jpg", DEFAULTS)).isEqualTo("image-blocked");
        assertThat(ImageUrls.parse("http://exemple.test:80/a.jpg", with(true, List.of()))
                        .port())
                .isEqualTo(80);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "ftp://exemple.test/a.jpg",
                "file:///etc/passwd",
                "gopher://exemple.test/",
                "javascript:alert(1)",
                "data:image/png;base64,AAAA",
                "//exemple.test/a.jpg",
                "https://user:pass@exemple.test/a.jpg",
                "https://user@exemple.test/a.jpg",
                "https://exemple.test:8443/a.jpg",
                "https://exemple.test:22/a.jpg",
                "https:///a.jpg"
            })
    void blocksForbiddenSchemesCredentialsAndPorts(String url) {
        assertThat(code(url, with(false, List.of()))).isIn("image-blocked", "image-invalid");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"", "   ", "not a url", "https://", "https://exemple.test/a b.jpg", "https://exemple.test/é.jpg"
            })
    void refusesMalformedAddresses(String url) {
        assertThat(code(url, DEFAULTS)).isEqualTo("image-invalid");
    }

    @Test
    void refusesTooLongAddresses() {
        assertThat(code("https://exemple.test/" + "a".repeat(ImageUrls.MAX_LENGTH), DEFAULTS))
                .isEqualTo("image-invalid");
    }

    @ParameterizedTest
    @CsvSource({
        "https://cdn.exemple.test/a.jpg,true",
        "https://exemple.test/a.jpg,true",
        "https://EXEMPLE.test./a.jpg,true",
        "https://evil-exemple.test/a.jpg,false",
        "https://exemple.test.evil.test/a.jpg,false",
        "https://autre.test/a.jpg,false"
    })
    void appliesTheDomainAllowList(String url, boolean accepted) {
        var properties = with(false, List.of("Exemple.test"));
        if (accepted) {
            assertThat(ImageUrls.parse(url, properties)).isNotNull();
        } else {
            assertThat(code(url, properties)).isEqualTo("image-blocked");
        }
    }

    @Test
    void writesIpv6HostsAndPortsInTheHostHeader() {
        var properties = with(true, List.of());
        assertThat(ImageUrls.parse("https://[2606:4700::1111]/a.png", properties)
                        .hostHeader())
                .isEqualTo("[2606:4700::1111]");
        assertThat(ImageUrls.parse(URI.create("http://exemple.test:443/a.png"), properties)
                        .hostHeader())
                .isEqualTo("exemple.test:443");
    }

    @Test
    void anAbsentPathBecomesRoot() {
        assertThat(ImageUrls.parse("https://exemple.test", DEFAULTS).path()).isEqualTo("/");
        assertThatThrownBy(() -> ImageUrls.parse((String) null, DEFAULTS)).isInstanceOf(ImageFailure.class);
    }
}
