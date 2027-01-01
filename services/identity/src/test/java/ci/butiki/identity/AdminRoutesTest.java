package ci.butiki.identity;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.account.Role;
import ci.butiki.identity.token.AccessTokens;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
 * support lit, seul un administrateur écrit. La recherche de comptes et le journal lui sont réservés.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"butiki.sms.provider=journal", "butiki.mail.provider=journal"})
@Import(TestcontainersConfiguration.class)
class AdminRoutesTest {

    private static final String READ = "READ";
    private static final String WRITE = "WRITE";
    private static final String ADMIN_ONLY = "ADMIN_ONLY";

    private static final Map<String, String> ACCESS = Map.ofEntries(
            Map.entry("PUT /admin/accounts/{id}/platform-role", WRITE),
            Map.entry("POST /admin/accounts/search", ADMIN_ONLY),
            Map.entry("GET /admin/accounts/audit", ADMIN_ONLY));

    private static final List<String> SECOND_FACTOR = List.of("pwd", "mfa");

    @LocalServerPort
    int port;

    @Autowired
    AccountRepository accounts;

    @Autowired
    AccessTokens accessTokens;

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
        return token(Role.SUPPORT, SECOND_FACTOR);
    }

    private Map<String, String> intruders() {
        return Map.of(
                "acheteur", token(null, SECOND_FACTOR),
                "support sans second facteur", token(Role.SUPPORT, List.of("pwd")),
                "administrateur sans second facteur", token(Role.ADMIN, List.of("pwd")));
    }

    private String token(Role role, List<String> amr) {
        Account account = Account.withEmail("route-" + UUID.randomUUID() + "@example.com");
        account.assignPlatformRole(role);
        return accessTokens
                .issue(accounts.save(account), UUID.randomUUID(), Optional.empty(), Instant.now(), amr, false)
                .value();
    }

    /** Appelle la route avec des identifiants inconnus et un corps vide : seul compte le refus d'accès. */
    private HttpResponse<String> call(String route, String token) throws Exception {
        String[] parts = route.split(" ");
        String path = parts[1].replaceAll("\\{[^}]+}", UUID.randomUUID().toString());
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("Cookie", Csrf.COOKIE)
                .header(Csrf.HEADER, Csrf.TOKEN)
                .header("X-Client-Ip", "198.51.100.7")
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
