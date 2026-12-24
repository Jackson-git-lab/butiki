package ci.butiki.identity.otp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.identity.Csrf;
import ci.butiki.identity.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Sans fournisseur SMS : le téléphone est fermé, aucun code n'est créé ni écrit. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"butiki.sms.provider=none", "butiki.mail.provider=journal"})
@Import(TestcontainersConfiguration.class)
class SmsDisabledTest {

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    int port;

    @Autowired
    OtpService otp;

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    @Test
    void phoneSignInIsAnnouncedAndRefused() throws Exception {
        var methods = http.send(request("/auth/methods").build(), HttpResponse.BodyHandlers.ofString());
        var code = http.send(
                request("/auth/otp")
                        .header("Content-Type", "application/json")
                        .header("Cookie", Csrf.COOKIE)
                        .header(Csrf.HEADER, Csrf.TOKEN)
                        .POST(HttpRequest.BodyPublishers.ofString("{\"phone\":\"+2250712345678\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(methods.body()).isEqualTo("{\"phone\":false}");
        assertThat(code.statusCode()).isEqualTo(503);
        assertThat(code.body()).contains("sms.unavailable");
    }

    @Test
    void payoutNumberCodeIsRefused() {
        assertThatThrownBy(() -> otp.requestPayoutNumberCode(
                        UUID.randomUUID(), UUID.randomUUID(), "+2250712345678", Locale.FRENCH))
                .isInstanceOf(OtpRejectedException.class);
    }
}
