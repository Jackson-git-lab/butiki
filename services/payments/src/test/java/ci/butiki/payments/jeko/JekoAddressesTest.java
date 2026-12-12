package ci.butiki.payments.jeko;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;

class JekoAddressesTest {

    private static final List<String> HOSTS = List.of("jeko.africa", "wave.com");

    private static JekoAddresses production() {
        return new JekoAddresses(URI.create("https://api.jeko.africa"), false, HOSTS);
    }

    @Test
    void onlyTheRealApiIsAcceptedOutsideTheSimulator() {
        for (String url : List.of(
                "http://api.jeko.africa",
                "https://api.jeko.africa.example.net",
                "https://api.jeko.africa:8443",
                "http://localhost:8090")) {
            assertThatThrownBy(() -> new JekoAddresses(URI.create(url), false, HOSTS))
                    .isInstanceOf(IllegalStateException.class);
        }
        assertThat(production()).isNotNull();
        assertThat(new JekoAddresses(URI.create("http://localhost:8090"), true, HOSTS))
                .isNotNull();
        assertThatThrownBy(() -> new JekoAddresses(URI.create("file:///tmp/jeko"), true, HOSTS))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aBrowserIsOnlySentToTrustedHosts() {
        JekoAddresses addresses = production();

        assertThat(addresses.browserUrl("https://pay.jeko.africa/pay_request/pr/1"))
                .hasHost("pay.jeko.africa");
        assertThat(addresses.browserUrl("https://pay.wave.com/c/1")).hasHost("pay.wave.com");
        for (String url : List.of(
                "http://pay.jeko.africa/1",
                "https://eviljeko.africa/1",
                "https://jeko.africa.example.net/1",
                "https://user@pay.jeko.africa/1",
                "javascript:alert(1)",
                "http://localhost:8090/sim/pay/1",
                "pas une adresse")) {
            assertThatThrownBy(() -> addresses.browserUrl(url)).isInstanceOf(JekoException.class);
        }
        assertThat(new JekoAddresses(URI.create("http://localhost:8090"), true, HOSTS)
                        .browserUrl("http://localhost:8090/sim/pay/1"))
                .hasPath("/sim/pay/1");
        assertThat(new JekoAddresses(URI.create("http://jeko-sim:8090"), true, HOSTS)
                        .browserUrl("http://localhost:8090/sim/pay/1"))
                .hasHost("localhost");
    }
}
