package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.shop.DnsLookup;
import ci.butiki.commerce.shop.ShopRepository;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Domaines personnalisés par HTTP avec PostgreSQL réel et un faux DNS : squat, perte d'offre, certificats. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class CustomDomainsTest {

    private static final String LEGAL = """
            {"sellerName":"Awa Diop","address":"Dakar","email":"awa@example.com",
             "phone":"+221771234567","taxesIncluded":true}
            """;

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ShopRepository shops;

    @Autowired
    PlatformTransactionManager transactionManager;

    @MockitoBean
    DnsLookup dns;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();
    private final List<String> proofs = new ArrayList<>();
    private final String host = "www.awa-" + UUID.randomUUID().toString().substring(0, 8) + ".com";

    private record Owner(UUID shopId, String token) {}

    @BeforeEach
    void dnsPointsToThePlatform() {
        when(dns.lookup(anyString(), anyString())).thenAnswer(call -> switch ((String) call.getArgument(1)) {
            case "TXT" -> List.copyOf(proofs);
            case "CNAME" -> List.of("boutiques.butiki.ci.");
            default -> List.of();
        });
    }

    @Test
    void aProvenDomainIsServedAndAnUnprovenClaimBlocksNobody() throws Exception {
        Owner squatter = shop("PRO");
        Owner awa = shop("BUSINESS");
        JsonNode claim = add(squatter);
        JsonNode domain = add(awa);
        assertThat(certificate(host)).isEqualTo(404);
        assertThat(get("/public/domains/" + host, null).statusCode()).isEqualTo(404);

        proofs.add(domain.get("txtValue").asString());
        assertThat(check(squatter, claim).get("status").asString()).isEqualTo("PENDING");
        assertThat(check(awa, domain).get("status").asString()).isEqualTo("ACTIVE");

        assertThat(certificate(host)).isEqualTo(200);
        assertThat(get("/public/domains/" + host, null).body()).contains("\"primaryHost\":\"" + host + "\"");

        // Même avec une preuve, un domaine servi ailleurs ne change pas de boutique.
        proofs.add(claim.get("txtValue").asString());
        JsonNode taken = check(squatter, claim);
        assertThat(taken.get("status").asString()).isEqualTo("PENDING");
        assertThat(taken.get("problems").get(0).asString()).isEqualTo("TAKEN");
    }

    @Test
    void losingTheOfferStopsCertificatesAndSendsVisitorsBackToTheSubdomain() throws Exception {
        Owner awa = shop("PRO");
        JsonNode domain = add(awa);
        proofs.add(domain.get("txtValue").asString());
        check(awa, domain);

        jdbc.update("update subscriptions.subscriptions set plan_code = 'ESSENTIEL' where shop_id = ?", awa.shopId());

        assertThat(certificate(host)).isEqualTo(404);
        var lookup = get("/public/domains/" + host, null);
        assertThat(lookup.statusCode()).isEqualTo(200);
        assertThat(lookup.body()).doesNotContain(host);
        var refused = send("POST", "/shops/" + awa.shopId() + "/domains", "{\"host\":\"autre.com\"}", awa.token());
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).contains("plan.feature-unavailable");
        // Retirer reste possible.
        var removed = send(
                "DELETE",
                "/shops/" + awa.shopId() + "/domains/" + domain.get("id").asString(),
                null,
                awa.token());
        assertThat(removed.statusCode()).isEqualTo(200);
        assertThat(get("/public/domains/" + host, null).statusCode()).isEqualTo(404);
    }

    private Owner shop(String plan) {
        UUID shopId = UUID.randomUUID();
        TestShops.create(shops, shopId, Country.SN);
        ShopContext.run(
                shopId,
                () -> new TransactionTemplate(transactionManager)
                        .execute(tx -> jdbc.update(
                                "update shop.shops set status = 'PUBLISHED', legal = ?::jsonb where id = ?",
                                LEGAL,
                                shopId)));
        jdbc.update("""
                insert into subscriptions.subscriptions
                    (shop_id, owner_account_id, country, plan_code, status, trial_granted, current_period_start,
                     current_period_end, next_action_at)
                values (?, ?, 'SN', ?, 'ACTIVE', false, now(), now() + interval '30 days',
                        now() + interval '30 days')
                """, shopId, UUID.randomUUID(), plan);
        return new Owner(shopId, tokens.owner(UUID.randomUUID(), shopId, Instant.now()));
    }

    private JsonNode add(Owner owner) throws Exception {
        var response =
                send("POST", "/shops/" + owner.shopId() + "/domains", "{\"host\":\"" + host + "\"}", owner.token());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return json.readTree(response.body()).get("domains").get(0);
    }

    private JsonNode check(Owner owner, JsonNode domain) throws Exception {
        var path = "/shops/" + owner.shopId() + "/domains/" + domain.get("id").asString() + "/check";
        var response = send("POST", path, null, owner.token());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return json.readTree(response.body()).get("domains").get(0);
    }

    private int certificate(String domain) throws Exception {
        return get("/internal/certificates?domain=" + domain, null).statusCode();
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        return send("GET", path, null, token);
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
