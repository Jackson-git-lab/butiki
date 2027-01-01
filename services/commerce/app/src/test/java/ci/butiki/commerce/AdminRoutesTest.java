package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Ce que l'équipe peut faire, route par route. Une nouvelle route d'administration doit être ajoutée au tableau : le
 * support lit, seul un administrateur écrit. Quelques lectures, comme le journal, lui sont réservées.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class AdminRoutesTest {

    private static final String READ = "READ";
    private static final String WRITE = "WRITE";
    private static final String ADMIN_ONLY = "ADMIN_ONLY";

    private static final Map<String, String> ACCESS = Map.ofEntries(
            Map.entry("GET /admin/overview", READ),
            Map.entry("GET /admin/audit", ADMIN_ONLY),
            Map.entry("GET /admin/shops", READ),
            Map.entry("GET /admin/shops/{id}", READ),
            Map.entry("GET /admin/shops/verifications", READ),
            Map.entry("POST /admin/shops/{id}/verification/decision", WRITE),
            Map.entry("POST /admin/shops/{id}/moderation", WRITE),
            Map.entry("POST /admin/shops/{id}/reopening", WRITE),
            Map.entry("POST /admin/shops/{shopId}/subscription/manual-period", WRITE),
            Map.entry("POST /admin/orders/search", READ),
            Map.entry("GET /admin/orders/{shopId}/{orderId}", READ),
            Map.entry("GET /admin/plans", READ),
            Map.entry("POST /admin/plans/{code}/prices", WRITE),
            Map.entry("PUT /admin/plans/{code}/availability", WRITE),
            Map.entry("GET /admin/reports", READ),
            Map.entry("POST /admin/reports/{id}/decision", WRITE),
            Map.entry("POST /admin/reports/{id}/erasure", WRITE),
            Map.entry("POST /admin/reports/products/{shopId}/{productId}/restore", WRITE));

    private static final List<String> SECOND_FACTOR = List.of("pwd", "mfa");

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping mappings;

    private final HttpClient http = HttpClient.newHttpClient();

    private Set<String> routes() {
        Set<String> routes = new TreeSet<>();
        mappings.getHandlerMethods()
                .forEach((info, handler) -> info.getPatternValues().stream()
                        .filter(pattern -> pattern.startsWith("/admin/"))
                        .forEach(pattern -> info.getMethodsCondition()
                                .getMethods()
                                .forEach(method -> routes.add(method + " " + pattern))));
        return routes;
    }

    @Test
    void everyAdministrationRouteHasADecidedAccess() {
        assertThat(routes()).containsExactlyInAnyOrderElementsOf(ACCESS.keySet());
    }

    @Test
    void supportReadsButChangesNothing() throws Exception {
        String support = support();
        List<String> wrong = new ArrayList<>();

        for (String route : routes()) {
            var response = call(route, support);
            boolean refused = response.statusCode() == 403;
            if (!ACCESS.get(route).equals(READ)
                    ? !refused || !response.body().contains("\"auth.forbidden\"")
                    : refused) {
                wrong.add(route + " -> " + response.statusCode());
            }
        }

        assertThat(wrong).isEmpty();
    }

    @Test
    void noOneOutsideTheTeamReachesAnything() throws Exception {
        List<String> wrong = new ArrayList<>();

        for (var intruder : intruders().entrySet()) {
            for (String route : routes()) {
                var response = call(route, intruder.getValue());
                if (response.statusCode() != 403) {
                    wrong.add(intruder.getKey() + " " + route + " -> " + response.statusCode());
                }
            }
        }
        for (String route : routes()) {
            int status = call(route, null).statusCode();
            if (status != 401 && status != 403) {
                wrong.add("sans jeton " + route + " -> " + status);
            }
        }

        assertThat(wrong).isEmpty();
    }

    private String support() {
        return tokens.platform(UUID.randomUUID(), "SUPPORT", true, Instant.now());
    }

    private Map<String, String> intruders() {
        UUID account = UUID.randomUUID();
        UUID shop = UUID.randomUUID();
        return Map.of(
                "acheteur", tokens.customer(account),
                "propriétaire de boutique", tokens.owner(account, shop),
                "employé de boutique", tokens.staff(account, shop, "ORDERS"),
                "support sans second facteur", tokens.platform(account, "SUPPORT", false, Instant.now()),
                "administrateur sans second facteur", tokens.platform(account, "ADMIN", false, Instant.now()));
    }

    /** Appelle la route avec des identifiants inconnus et un corps vide : seul compte le refus d'accès. */
    private HttpResponse<String> call(String route, String token) throws Exception {
        String[] parts = route.split(" ");
        String path = parts[1].replaceAll("\\{[^}]+}", UUID.randomUUID().toString());
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(
                        parts[0],
                        parts[0].equals("GET")
                                ? HttpRequest.BodyPublishers.noBody()
                                : HttpRequest.BodyPublishers.ofString("{}"));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
