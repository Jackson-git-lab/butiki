package ci.butiki.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Limitation de débit, avec des plafonds bas (2 requêtes d'un coup, puis 1 par seconde ; 5 pour le catalogue en cache)
 * et Caddy devant.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "RATE_LIMIT_PER_SECOND=1",
            "RATE_LIMIT_BURST=2",
            "CATALOGUE_RATE_LIMIT_PER_SECOND=1",
            "CATALOGUE_RATE_LIMIT_BURST=5",
            "TRUSTED_PROXIES=1"
        })
@Import(TestcontainersConfiguration.class)
class RateLimitTest {

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    int port;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        registry.add("IDENTITY_URL", FakeService::url);
        registry.add("COMMERCE_URL", FakeService::url);
    }

    /** Requête telle que Caddy la transmet : l'IP du client est la dernière entrée de X-Forwarded-For. */
    private int callFrom(String clientIp) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/auth/otp"))
                .header("X-Forwarded-For", clientIp)
                .build();
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    @Test
    void refusesWith429BeyondTheBurst() throws Exception {
        List<Integer> statuses = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            statuses.add(callFrom("203.0.113.10"));
        }

        assertThat(statuses.subList(0, 2)).containsOnly(200);
        assertThat(statuses).contains(429);
    }

    @Test
    void countsEachClientIpSeparately() throws Exception {
        for (int i = 0; i < 4; i++) {
            callFrom("203.0.113.20");
        }

        assertThat(callFrom("203.0.113.21")).isEqualTo(200);
    }

    @Test
    void ignoresAddressesTheClientAddsItself() throws Exception {
        // Le client invente une première adresse ; seule celle ajoutée par Caddy (la dernière) compte.
        for (int i = 0; i < 4; i++) {
            callFrom("198.51.100." + i + ", 203.0.113.30");
        }

        assertThat(callFrom("198.51.100.99, 203.0.113.30")).isEqualTo(429);
    }

    /** Lecture faite par la vitrine pour son cache : sans X-Forwarded-For. */
    private int cachedRead(String path) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    @Test
    void givesCachedCatalogueReadsTheirOwnHigherLimit() throws Exception {
        // Première requête hors mesure : au démarrage, elle peut durer assez pour que le compteur se remplisse.
        callFrom("203.0.113.50");
        List<Integer> statuses = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            statuses.add(cachedRead("/public/shops/chez-awa/products"));
        }

        assertThat(statuses.subList(0, 5)).containsOnly(200);
        assertThat(statuses).contains(429);
        // Le compteur des autres appels venus de la même adresse n'a pas été entamé.
        assertThat(cachedRead("/public/tracking/jeton")).isEqualTo(200);
    }

    @Test
    void keepsTheVisitorLimitForCatalogueReadsComingThroughTheProxy() throws Exception {
        List<Integer> statuses = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            var request = HttpRequest.newBuilder(
                            URI.create("http://localhost:" + port + "/public/shops/chez-awa/categories"))
                    .header("X-Forwarded-For", "203.0.113.40")
                    .build();
            statuses.add(
                    http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode());
        }

        assertThat(statuses).contains(429);
    }
}
