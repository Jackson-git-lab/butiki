package ci.butiki.payments;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** L'argent reste au propriétaire : aucune route de boutique de Paiements n'est ouverte à un employé. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class StaffRoutesTest {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping mappings;

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void everyShopRouteIsForTheOwnerOnly() {
        List<String> checked = new ArrayList<>();

        mappings.getHandlerMethods().forEach((info, handler) -> {
            if (info.getPatternValues().stream().noneMatch(p -> p.startsWith("/shops/{shopId}/"))) {
                return;
            }
            PreAuthorize rule = AnnotatedElementUtils.findMergedAnnotation(handler.getMethod(), PreAuthorize.class);
            if (rule == null) {
                rule = AnnotatedElementUtils.findMergedAnnotation(handler.getBeanType(), PreAuthorize.class);
            }
            assertThat(rule).as(info.toString()).isNotNull();
            assertThat(rule.value()).as(info.toString()).isEqualTo("@shopAccess.owns(#shopId)");
            checked.add(info.toString());
        });

        assertThat(checked).isNotEmpty();
    }

    @Test
    void theOwnerOfAnotherShopReachesNoShopRoute() throws Exception {
        UUID target = UUID.randomUUID();
        String intruder = tokens.owner(UUID.randomUUID(), UUID.randomUUID());
        List<String> wrong = new ArrayList<>();
        int called = 0;

        for (var info : mappings.getHandlerMethods().keySet()) {
            for (String pattern : info.getPatternValues()) {
                if (!pattern.startsWith("/shops/{shopId}/")) {
                    continue;
                }
                String path = pattern.replace("{shopId}", target.toString())
                        .replaceAll("\\{[^}]+}", UUID.randomUUID().toString());
                for (var method : info.getMethodsCondition().getMethods()) {
                    var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                            .header("Authorization", "Bearer " + intruder)
                            .header("Content-Type", "application/json")
                            .method(
                                    method.name(),
                                    method == RequestMethod.GET || method == RequestMethod.DELETE
                                            ? HttpRequest.BodyPublishers.noBody()
                                            : HttpRequest.BodyPublishers.ofString("{}"))
                            .build();
                    var response = http.send(request, HttpResponse.BodyHandlers.ofString());
                    called++;
                    if (response.statusCode() != 403) {
                        wrong.add(method + " " + pattern + " -> " + response.statusCode());
                    }
                }
            }
        }

        assertThat(called).isPositive();
        assertThat(wrong).isEmpty();
    }
}
