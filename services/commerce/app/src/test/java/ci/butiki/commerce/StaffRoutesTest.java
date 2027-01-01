package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.shop.ShopRepository;
import ci.butiki.commerce.tenancy.Country;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Ce qu'un employé peut faire, route par route. Une nouvelle route de boutique doit être ajoutée au tableau : elle
 * reste au propriétaire tant qu'elle n'est pas marquée {@code @StaffAccess}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class StaffRoutesTest {

    private static final String OWNER = "OWNER";
    private static final String ANY = "ANY";

    private static final Map<String, String> ACCESS = Map.ofEntries(
            Map.entry("GET /shops/{shopId}", ANY),
            Map.entry("GET /shops/{shopId}/legal", OWNER),
            Map.entry("PUT /shops/{shopId}/legal", OWNER),
            Map.entry("PUT /shops/{shopId}/theme", OWNER),
            Map.entry("GET /shops/{shopId}/ads", OWNER),
            Map.entry("POST /shops/{shopId}/ads", OWNER),
            Map.entry("PUT /shops/{shopId}/ads/{adId}", OWNER),
            Map.entry("DELETE /shops/{shopId}/ads/{adId}", OWNER),
            Map.entry("PUT /shops/{shopId}/ads/order", OWNER),
            Map.entry("PUT /shops/{shopId}/ads/settings", OWNER),
            Map.entry("POST /shops/{shopId}/publish", OWNER),
            Map.entry("POST /shops/{shopId}/unpublish", OWNER),
            Map.entry("GET /shops/{shopId}/domains", OWNER),
            Map.entry("POST /shops/{shopId}/domains", OWNER),
            Map.entry("POST /shops/{shopId}/domains/{domainId}/check", OWNER),
            Map.entry("PUT /shops/{shopId}/domains/{domainId}/primary", OWNER),
            Map.entry("DELETE /shops/{shopId}/domains/{domainId}", OWNER),
            Map.entry("GET /shops/{shopId}/verification", OWNER),
            Map.entry("GET /shops/{shopId}/closure", OWNER),
            Map.entry("POST /shops/{shopId}/closure", OWNER),
            Map.entry("POST /shops/{shopId}/team-invitations", OWNER),
            Map.entry("GET /shops/{shopId}/subscription", OWNER),
            Map.entry("GET /shops/{shopId}/subscription/checkout", OWNER),
            Map.entry("POST /shops/{shopId}/subscription/checkout", OWNER),
            Map.entry("GET /shops/{shopId}/invoices", OWNER),
            Map.entry("GET /shops/{shopId}/invoices/{invoiceId}/pdf", OWNER),
            Map.entry("GET /shops/{shopId}/exports/sales.csv", OWNER),
            Map.entry("GET /shops/{shopId}/exports/invoices.csv", OWNER),
            Map.entry("GET /shops/{shopId}/orders", "ORDERS"),
            Map.entry("GET /shops/{shopId}/orders/{orderId}", "ORDERS"),
            Map.entry("POST /shops/{shopId}/orders/{orderId}/status", "ORDERS"),
            Map.entry("POST /shops/{shopId}/orders/{orderId}/refund", OWNER),
            Map.entry("GET /shops/{shopId}/products", "CATALOG"),
            Map.entry("POST /shops/{shopId}/products", "CATALOG"),
            Map.entry("GET /shops/{shopId}/products/{productId}", "CATALOG"),
            Map.entry("PUT /shops/{shopId}/products/{productId}", "CATALOG"),
            Map.entry("DELETE /shops/{shopId}/products/{productId}", "CATALOG"),
            Map.entry("POST /shops/{shopId}/products/import", OWNER),
            Map.entry("GET /shops/{shopId}/products/import/template.csv", OWNER),
            Map.entry("GET /shops/{shopId}/categories", "CATALOG"),
            Map.entry("POST /shops/{shopId}/categories", "CATALOG"),
            Map.entry("DELETE /shops/{shopId}/categories/{categoryId}", "CATALOG"),
            Map.entry("POST /shops/{shopId}/media", "CATALOG"),
            Map.entry("POST /shops/{shopId}/media/{mediaId}/complete", "CATALOG"),
            Map.entry("GET /shops/{shopId}/media/{mediaId}", "CATALOG"),
            Map.entry("GET /shops/{shopId}/customers", "CUSTOMERS"),
            Map.entry("GET /shops/{shopId}/customers/{customerId}", "CUSTOMERS"),
            Map.entry("PUT /shops/{shopId}/customers/{customerId}", "CUSTOMERS"),
            Map.entry("POST /shops/{shopId}/customers/{customerId}/marketing-consent/revoke", "CUSTOMERS"),
            Map.entry("GET /shops/{shopId}/customers/{customerId}/export", OWNER),
            Map.entry("POST /shops/{shopId}/customers/{customerId}/erasure", OWNER),
            Map.entry("GET /shops/{shopId}/sms-subscribers", "CUSTOMERS"),
            Map.entry("GET /shops/{shopId}/blocked-phones", "CUSTOMERS"),
            Map.entry("POST /shops/{shopId}/blocked-phones", "CUSTOMERS"),
            Map.entry("DELETE /shops/{shopId}/blocked-phones/{blockedPhoneId}", "CUSTOMERS"),
            Map.entry("GET /shops/{shopId}/delivery", "DELIVERY"),
            Map.entry("PUT /shops/{shopId}/delivery/options", "DELIVERY"),
            Map.entry("POST /shops/{shopId}/delivery/zones", "DELIVERY"),
            Map.entry("PUT /shops/{shopId}/delivery/zones/{zoneId}", "DELIVERY"),
            Map.entry("DELETE /shops/{shopId}/delivery/zones/{zoneId}", "DELIVERY"),
            Map.entry("GET /shops/{shopId}/delivery/pickup-points", "DELIVERY"),
            Map.entry("POST /shops/{shopId}/delivery/pickup-points", "DELIVERY"),
            Map.entry("PUT /shops/{shopId}/delivery/pickup-points/{pointId}", "DELIVERY"),
            Map.entry("DELETE /shops/{shopId}/delivery/pickup-points/{pointId}", "DELIVERY"),
            Map.entry("GET /shops/{shopId}/promo-codes", "PROMOTIONS"),
            Map.entry("POST /shops/{shopId}/promo-codes", "PROMOTIONS"),
            Map.entry("PUT /shops/{shopId}/promo-codes/{promoCodeId}", "PROMOTIONS"),
            Map.entry("POST /shops/{shopId}/promo-codes/{promoCodeId}/activate", "PROMOTIONS"),
            Map.entry("POST /shops/{shopId}/promo-codes/{promoCodeId}/deactivate", "PROMOTIONS"),
            Map.entry("DELETE /shops/{shopId}/promo-codes/{promoCodeId}", "PROMOTIONS"),
            Map.entry("GET /shops/{shopId}/stats/overview", "STATS"),
            Map.entry("GET /shops/{shopId}/dashboard", "STATS"));

    /** Les permissions de chaque profil d'Identité, et un employé sans profil. */
    private static final List<Set<String>> PROFILES = List.of(
            Set.of(),
            Set.of("ORDERS"),
            Set.of("ORDERS", "CATALOG"),
            Set.of("ORDERS", "CATALOG", "CUSTOMERS", "DELIVERY", "PROMOTIONS", "STATS"));

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ShopRepository shops;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping mappings;

    private final HttpClient http = HttpClient.newHttpClient();

    /** Routes de boutique déclarées, avec le type de contenu attendu quand il y en a un. */
    private Map<String, MediaType> routes() {
        Map<String, MediaType> routes = new TreeMap<>();
        mappings.getHandlerMethods().forEach((info, handler) -> {
            for (String pattern : info.getPatternValues()) {
                if (pattern.equals("/shops/{shopId}") || pattern.startsWith("/shops/{shopId}/")) {
                    var consumes = info.getConsumesCondition().getConsumableMediaTypes();
                    MediaType type = consumes.isEmpty()
                            ? MediaType.APPLICATION_JSON
                            : consumes.iterator().next();
                    info.getMethodsCondition().getMethods().forEach(method -> routes.put(method + " " + pattern, type));
                }
            }
        });
        return routes;
    }

    @Test
    void everyShopRouteHasADecidedAccess() {
        assertThat(routes().keySet()).containsExactlyInAnyOrderElementsOf(ACCESS.keySet());
    }

    @Test
    void eachProfileOnlyReachesItsRoutes() throws Exception {
        // Business : sinon les points de retrait répondraient 403 pour l'offre, et non pour le profil.
        UUID shopId = shop("BUSINESS");
        List<String> wrong = new ArrayList<>();

        for (Set<String> profile : PROFILES) {
            String token = tokens.staff(UUID.randomUUID(), shopId, profile.toArray(String[]::new));
            for (var route : routes().entrySet()) {
                String needed = ACCESS.get(route.getKey());
                boolean allowed = needed.equals(ANY) ? !profile.isEmpty() : profile.contains(needed);
                var response = call(route.getKey(), route.getValue(), shopId, token);
                if (allowed == (response.statusCode() == 403)) {
                    wrong.add(profile + " " + route.getKey() + " -> " + response.statusCode());
                }
            }
        }

        assertThat(wrong).isEmpty();
    }

    @Test
    void withoutATeamInThePlanEmployeesAreShutOutUntilItComesBack() throws Exception {
        for (String plan : new String[] {null, "ESSENTIEL"}) {
            UUID shopId = shop(plan);

            var refused = read(shopId, tokens.staff(UUID.randomUUID(), shopId, "ORDERS"));

            assertThat(refused.statusCode()).isEqualTo(403);
            assertThat(refused.body()).contains("\"code\":\"team.not-in-plan\"");
            assertThat(read(shopId, tokens.owner(UUID.randomUUID(), shopId)).statusCode())
                    .isEqualTo(200);
        }

        UUID shopId = shop("ESSENTIEL");
        String staff = tokens.staff(UUID.randomUUID(), shopId, "ORDERS");
        jdbc.update("update subscriptions.subscriptions set plan_code = 'BUSINESS' where shop_id = ?", shopId);
        assertThat(read(shopId, staff).statusCode()).isEqualTo(200);
    }

    @Test
    void anEmployeeOfOneShopHasNoAccessToAnother() throws Exception {
        UUID workplace = shop("PRO");
        UUID other = shop("PRO");

        var refused = read(other, tokens.staff(UUID.randomUUID(), workplace, "ORDERS"));

        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).contains("\"code\":\"auth.forbidden\"");
    }

    @Test
    void noOneFromAnotherShopReachesAnyShopRoute() throws Exception {
        UUID target = shop("PRO");
        UUID elsewhere = shop("PRO");
        var intruders = Map.of(
                "propriétaire d'une autre boutique", tokens.owner(UUID.randomUUID(), elsewhere),
                "employé d'une autre boutique",
                        tokens.staff(
                                UUID.randomUUID(), elsewhere, PROFILES.getLast().toArray(String[]::new)));
        List<String> wrong = new ArrayList<>();

        for (var intruder : intruders.entrySet()) {
            for (var route : routes().entrySet()) {
                var response = call(route.getKey(), route.getValue(), target, intruder.getValue());
                if (response.statusCode() != 403 || !response.body().contains("\"code\":\"auth.forbidden\"")) {
                    wrong.add(intruder.getKey() + " " + route.getKey() + " -> " + response.statusCode());
                }
            }
        }

        assertThat(wrong).isEmpty();
    }

    /** Boutique avec l'offre active donnée ; aucune offre payée si {@code planCode} est vide. */
    private UUID shop(String planCode) {
        UUID shopId = UUID.randomUUID();
        TestShops.create(shops, shopId, Country.SN);
        if (planCode != null) {
            jdbc.update("""
                    insert into subscriptions.subscriptions
                        (shop_id, owner_account_id, country, plan_code, status, trial_granted, current_period_start,
                         current_period_end, next_action_at)
                    values (?, ?, 'SN', ?, 'ACTIVE', false, now(), now() + interval '30 days',
                            now() + interval '30 days')
                    """, shopId, UUID.randomUUID(), planCode);
        }
        return shopId;
    }

    private HttpResponse<String> read(UUID shopId, String token) throws Exception {
        return call("GET /shops/{shopId}", MediaType.APPLICATION_JSON, shopId, token);
    }

    /** Appelle la route avec des identifiants inconnus : seul compte le refus d'accès (403) ou non. */
    private HttpResponse<String> call(String route, MediaType type, UUID shopId, String token) throws Exception {
        String[] parts = route.split(" ");
        String path = parts[1].replace("{shopId}", shopId.toString())
                .replaceAll("\\{[^}]+}", UUID.randomUUID().toString());
        String contentType = MediaType.MULTIPART_FORM_DATA.equals(type) ? type + "; boundary=limite" : type.toString();
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", contentType)
                .method(
                        parts[0],
                        parts[0].equals("GET") || parts[0].equals("DELETE")
                                ? HttpRequest.BodyPublishers.noBody()
                                : HttpRequest.BodyPublishers.ofString("{}"));
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
