package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.shop.ShopOwners;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Recherche avancée de la vitrine contre PostgreSQL et Valkey réels : accents, fautes de frappe, classement, filtres,
 * curseur, isolation entre boutiques, offre sans recherche avancée, limite de débit et cache de suggestions.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class AdvancedSearchTest {

    private static final String LEGAL = """
            {"sellerName":"Awa Koné","address":"Cocody Riviera 2, Abidjan","email":"awa@example.com",
             "phone":"+2250712345678","taxesIncluded":true}
            """;
    private static final AtomicInteger IPS = new AtomicInteger();

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    StringRedisTemplate redis;

    @MockitoBean
    ShopOwners owners;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();
    /** Une adresse par test : la limite de débit est par adresse, les tests ne se gênent pas. */
    private String ip;

    private record Shop(UUID id, String slug, String owner) {}

    @BeforeEach
    void freshAddress() {
        ip = "10.20." + (IPS.incrementAndGet() / 250) + "." + (IPS.get() % 250);
    }

    // ---- texte -------------------------------------------------------------------------------------------------

    @Test
    void ignoresAccentsAndCase() throws Exception {
        Shop shop = catalogue(true);

        assertThat(names(shop, "q=attieke")).containsExactly("Attiéké poisson");
        assertThat(names(shop, "q=ATTIÉKÉ")).containsExactly("Attiéké poisson");
        assertThat(names(shop, "q=soiree")).containsExactly("Robe de soirée");
        assertThat(names(shop, "q=CHAUSSURES%20HOMME")).containsExactly("Chaussures homme");
    }

    @Test
    void matchesWordStartsAndToleratesLightTypos() throws Exception {
        Shop shop = catalogue(true);

        assertThat(names(shop, "q=rob")).contains("Robe en wax rouge", "Robe de soirée");
        assertThat(names(shop, "q=atieke%20poison")).containsExactly("Attiéké poisson");
        assertThat(names(shop, "q=robbe")).contains("Robe en wax rouge", "Robe de soirée");
        assertThat(names(shop, "q=chausures")).containsExactly("Chaussures homme");
        assertThat(names(shop, "q=ordinateur")).isEmpty();
    }

    @Test
    void ranksNameMatchesBeforeDescriptionMatches() throws Exception {
        Shop shop = catalogue(true);

        List<String> result = names(shop, "q=robe");

        assertThat(result).hasSize(3);
        assertThat(result.subList(0, 2)).containsExactlyInAnyOrder("Robe en wax rouge", "Robe de soirée");
        assertThat(result.get(2)).isEqualTo("Sac en cuir");
        assertThat(search(shop, "q=robe").get("sort").asString()).isEqualTo("relevance");
    }

    @Test
    void anExactStartOfNameComesFirst() throws Exception {
        Shop shop = shop(true);
        product(shop, "{\"name\":\"Sac de robe\",\"priceAmount\":4000,\"status\":\"ACTIVE\"}");
        product(shop, "{\"name\":\"Robe\",\"priceAmount\":4000,\"status\":\"ACTIVE\"}");
        product(shop, "{\"name\":\"Robe longue\",\"priceAmount\":4000,\"status\":\"ACTIVE\"}");

        List<String> result = names(shop, "q=robe");

        assertThat(result.subList(0, 2)).containsExactlyInAnyOrder("Robe", "Robe longue");
        assertThat(result.getLast()).isEqualTo("Sac de robe");
    }

    @Test
    void highlightsTheMatchedWordsWithoutHtml() throws Exception {
        Shop shop = catalogue(true);

        JsonNode hit = search(shop, "q=attieke&highlight=true").get("items").get(0);

        assertThat(hit.get("nameParts").get(0).get("text").asString()).isEqualTo("Attiéké");
        assertThat(hit.get("nameParts").get(0).get("match").asBoolean()).isTrue();
        assertThat(hit.get("nameParts").get(1).get("match").asBoolean()).isFalse();
        assertThat(search(shop, "q=attieke")
                        .get("items")
                        .get(0)
                        .get("nameParts")
                        .isNull())
                .as("le surlignage est facultatif")
                .isTrue();
    }

    @Test
    void injectionAttemptsAreJustText() throws Exception {
        Shop shop = catalogue(true);

        for (String attack : List.of("'; DROP TABLE catalog.products; --", "robe' OR '1'='1", "robe:*) | (x")) {
            var response = get(shop, "/products/search?q=" + enc(attack));
            assertThat(response.statusCode()).as(attack).isEqualTo(200);
            assertThat(names(shop, "q=" + enc(attack))).as(attack).doesNotContain("Attiéké poisson", "Pagne");
        }
        // Rien d'exploitable dans la requête (que de la ponctuation et des opérateurs) : la liste habituelle.
        assertThat(names(shop, "q=" + enc("\\\"&|!():*<->"))).hasSize(6);
        assertThat(jdbc.queryForObject("select count(*) from catalog.products", Long.class))
                .isPositive();
    }

    // ---- filtres et tris ---------------------------------------------------------------------------------------

    @Test
    void combinesCategoryPriceStockAndOptionFilters() throws Exception {
        Shop shop = catalogue(true);
        String clothes = facetCategory(shop);

        assertThat(names(shop, "category=" + clothes)).containsExactlyInAnyOrder("Robe en wax rouge", "Robe de soirée");
        assertThat(names(shop, "category=" + clothes + "&maxPrice=20000")).containsExactly("Robe en wax rouge");
        assertThat(names(shop, "minPrice=12000&maxPrice=15000&sort=price_asc"))
                .containsExactly("Sac en cuir", "Robe en wax rouge");
        assertThat(names(shop, "inStock=true&sort=price_asc"))
                .doesNotContain("Pagne")
                .contains("Attiéké poisson");
        assertThat(names(shop, "q=robe&inStock=true&maxPrice=15000"))
                .containsExactly("Robe en wax rouge", "Sac en cuir");
        assertThat(names(shop, "option=Taille:M")).containsExactly("Robe en wax rouge");
        assertThat(names(shop, "option=taille:m&option=Couleur:Rouge")).containsExactly("Robe en wax rouge");
        assertThat(names(shop, "option=Taille:M&option=Taille:L")).containsExactly("Robe en wax rouge");
        assertThat(names(shop, "option=Taille:XL")).isEmpty();
        // La variante M de la robe est épuisée : « en stock » s'applique à la variante demandée, pas au produit.
        assertThat(names(shop, "option=Taille:M&inStock=true")).isEmpty();
        assertThat(names(shop, "option=Taille:L&inStock=true")).containsExactly("Robe en wax rouge");
        assertThat(names(shop, "option=Taille:M&option=Couleur:Bleu")).isEmpty();
    }

    @Test
    void sortsByPriceAndNewest() throws Exception {
        Shop shop = catalogue(true);

        assertThat(names(shop, "sort=price_asc")).startsWith("Attiéké poisson", "Pagne");
        assertThat(names(shop, "sort=price_desc")).startsWith("Robe de soirée");
        assertThat(names(shop, "sort=newest")).startsWith("Chaussures homme");
        assertThat(names(shop, "")).as("sans q ni tri : nouveautés").startsWith("Chaussures homme");
        assertThat(names(shop, "sort=relevance"))
                .as("pertinence sans texte : nouveautés")
                .startsWith("Chaussures homme");
    }

    @Test
    void facetsListPriceRangeAndOptions() throws Exception {
        Shop shop = catalogue(true);

        JsonNode facets = json.readTree(get(shop, "/products/facets").body());

        assertThat(facets.get("minPrice").asLong()).isEqualTo(1500);
        assertThat(facets.get("maxPrice").asLong()).isEqualTo(30000);
        assertThat(facets.get("options").get("Taille"))
                .extracting(JsonNode::asString)
                .containsExactly("L", "M");
    }

    // ---- curseur -----------------------------------------------------------------------------------------------

    @Test
    void cursorPaginationVisitsEveryProductOnceForEachSort() throws Exception {
        Shop shop = shop(true);
        for (int i = 1; i <= 9; i++) {
            // Prix identiques deux à deux, pour exercer le départage par identifiant.
            product(
                    shop,
                    "{\"name\":\"Robe modèle %d\",\"priceAmount\":%d,\"status\":\"ACTIVE\"}"
                            .formatted(i, 1000 * ((i + 1) / 2)));
        }

        for (String sort : List.of("relevance", "newest", "price_asc", "price_desc")) {
            var seen = new ArrayList<String>();
            String cursor = null;
            int pages = 0;
            do {
                JsonNode page =
                        search(shop, "q=robe&sort=" + sort + "&limit=4" + (cursor == null ? "" : "&cursor=" + cursor));
                page.get("items")
                        .forEach(i -> seen.add(i.get("product").get("id").asString()));
                if (cursor == null) {
                    assertThat(page.get("totalItems").asLong()).as(sort).isEqualTo(9);
                } else {
                    assertThat(page.get("totalItems").isNull()).as(sort).isTrue();
                }
                cursor = page.get("nextCursor").isNull()
                        ? null
                        : page.get("nextCursor").asString();
                pages++;
            } while (cursor != null && pages < 10);
            assertThat(pages).as(sort).isEqualTo(3);
            assertThat(seen).as(sort).hasSize(9).doesNotHaveDuplicates();
        }
    }

    @Test
    void cursorStaysStableWhenProductsAreAddedBetweenPages() throws Exception {
        Shop shop = shop(true);
        for (int i = 1; i <= 6; i++) {
            product(shop, "{\"name\":\"Pagne %d\",\"priceAmount\":%d,\"status\":\"ACTIVE\"}".formatted(i, 1000 * i));
        }
        JsonNode first = search(shop, "sort=price_asc&limit=3");
        product(shop, "{\"name\":\"Pagne nouveau\",\"priceAmount\":500,\"status\":\"ACTIVE\"}");

        JsonNode second = search(
                shop, "sort=price_asc&limit=3&cursor=" + first.get("nextCursor").asString());

        assertThat(second.get("items"))
                .extracting(i -> i.get("product").get("name").asString())
                .containsExactly("Pagne 4", "Pagne 5", "Pagne 6");
        assertThat(second.get("nextCursor").isNull()).isTrue();
    }

    @Test
    void aCursorOnlyServesTheSearchThatIssuedIt() throws Exception {
        Shop shop = catalogue(true);
        String cursor = search(shop, "sort=price_asc&limit=2").get("nextCursor").asString();

        assertThat(get(shop, "/products/search?sort=price_desc&limit=2&cursor=" + cursor)
                        .statusCode())
                .isEqualTo(400);
        assertThat(get(shop, "/products/search?sort=price_asc&q=robe&cursor=" + cursor)
                        .statusCode())
                .isEqualTo(400);
        assertThat(get(shop, "/products/search?cursor=n-importe-quoi").statusCode())
                .isEqualTo(400);
    }

    // ---- bornes, isolation, offre ------------------------------------------------------------------------------

    @Test
    void rejectsOversizedOrMalformedParameters() throws Exception {
        Shop shop = catalogue(true);

        var tooLong = get(shop, "/products/search?q=" + "a".repeat(101));
        assertThat(tooLong.statusCode()).isEqualTo(400);
        assertThat(json.readTree(tooLong.body()).get("code").asString()).isEqualTo("search.invalid");
        assertThat(get(shop, "/products/search?sort=hasard").statusCode()).isEqualTo(400);
        assertThat(get(shop, "/products/search?minPrice=10&maxPrice=5").statusCode())
                .isEqualTo(400);
        assertThat(get(shop, "/products/search?option=Taille").statusCode()).isEqualTo(400);
        assertThat(get(shop, "/products/search?category=pas-un-uuid").statusCode())
                .isEqualTo(400);
        assertThat(get(shop, "/products/suggest?q=" + "a".repeat(101)).statusCode())
                .isEqualTo(400);
        assertThat(json.readTree(get(shop, "/products/search?limit=1000").body())
                        .get("items"))
                .hasSizeLessThanOrEqualTo(48);
    }

    @Test
    void shopsNeverSeeEachOthersProducts() throws Exception {
        Shop a = catalogue(true);
        Shop b = shop(true);
        product(b, "{\"name\":\"Robe jaune\",\"priceAmount\":7000,\"status\":\"ACTIVE\"}");

        assertThat(names(b, "q=robe")).containsExactly("Robe jaune");
        assertThat(names(a, "q=jaune")).isEmpty();
        assertThat(names(b, "q=attieke")).isEmpty();
        assertThat(suggestions(b, "ro")).containsExactly("Robe jaune");
        assertThat(suggestions(a, "ro")).doesNotContain("Robe jaune");
        assertThat(json.readTree(get(b, "/products/facets").body())
                        .get("maxPrice")
                        .asLong())
                .isEqualTo(7000);
    }

    @Test
    void draftAndArchivedProductsAreNotFound() throws Exception {
        Shop shop = shop(true);
        product(shop, "{\"name\":\"Robe brouillon\",\"priceAmount\":7000}");
        product(shop, "{\"name\":\"Robe archivée\",\"priceAmount\":7000,\"status\":\"ARCHIVED\"}");
        product(shop, "{\"name\":\"Robe en vente\",\"priceAmount\":7000,\"status\":\"ACTIVE\"}");

        assertThat(names(shop, "q=robe")).containsExactly("Robe en vente");
        assertThat(suggestions(shop, "robe")).containsExactly("Robe en vente");
    }

    @Test
    void shopsWithoutAdvancedSearchKeepTheSimpleSearch() throws Exception {
        Shop shop = catalogue(false);

        for (String path : List.of("/products/search?q=robe", "/products/suggest?q=robe", "/products/facets")) {
            var response = get(shop, path);
            assertThat(response.statusCode()).as(path).isEqualTo(403);
            assertThat(json.readTree(response.body()).get("code").asString()).isEqualTo("search.not-included");
        }
        var simple = send("GET", "/public/shops/" + shop.slug() + "/products?q=attieke", null, null, ip);
        assertThat(simple.statusCode()).isEqualTo(200);
        assertThat(json.readTree(simple.body()).get("items").get(0).get("name").asString())
                .isEqualTo("Attiéké poisson");
    }

    @Test
    void anUnpublishedShopIsNotFound() throws Exception {
        assertThat(send("GET", "/public/shops/inconnue-" + UUID.randomUUID() + "/products/search?q=a", null, null, ip)
                        .statusCode())
                .isEqualTo(404);
    }

    // ---- débit et cache ----------------------------------------------------------------------------------------

    @Test
    void searchesAreLimitedPerAddressAndShop() throws Exception {
        Shop shop = catalogue(true);
        Shop other = shop(true);

        for (int i = 0; i < 60; i++) {
            assertThat(get(shop, "/products/search?q=robe").statusCode()).isEqualTo(200);
        }
        var refused = get(shop, "/products/search?q=robe");

        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(json.readTree(refused.body()).get("code").asString()).isEqualTo("search.too-many");
        assertThat(Long.parseLong(refused.headers().firstValue("Retry-After").orElseThrow()))
                .isBetween(1L, 60L);
        assertThat(get(other, "/products/search?q=robe").statusCode())
                .as("une autre boutique")
                .isEqualTo(200);
        assertThat(send("GET", "/public/shops/" + shop.slug() + "/products/search?q=robe", null, null, "203.0.113.9")
                        .statusCode())
                .as("une autre adresse")
                .isEqualTo(200);
        assertThat(get(shop, "/products/suggest?q=robe").statusCode())
                .as("compteur de suggestions à part")
                .isEqualTo(200);
    }

    @Test
    void suggestionsAreCachedPerShopAndInvalidatedWhenAProductChanges() throws Exception {
        Shop shop = catalogue(true);

        assertThat(suggestions(shop, "ro")).containsExactlyInAnyOrder("Robe en wax rouge", "Robe de soirée");
        var keys = redis.keys("commerce:suggest:" + shop.id() + ":*");
        assertThat(keys).as("clé préfixée par la boutique").hasSize(1);
        assertThat(redis.getExpire(keys.iterator().next())).as("cache court").isBetween(1L, 60L);
        // Valeur remplacée dans Valkey : la deuxième réponse ne peut venir que du cache.
        redis.opsForValue()
                .set(keys.iterator().next(), "[{\"productId\":\"" + UUID.randomUUID() + "\",\"name\":\"Du cache\"}]");
        assertThat(suggestions(shop, "ro")).as("servi par le cache").containsExactly("Du cache");

        product(shop, "{\"name\":\"Robe bleue\",\"priceAmount\":8000,\"status\":\"ACTIVE\"}");

        assertThat(suggestions(shop, "ro"))
                .as("cache invalidé par le produit créé")
                .contains("Robe bleue", "Robe de soirée")
                .doesNotContain("Du cache");
    }

    @Test
    void suggestionsListNamesByPrefixAccentInsensitively() throws Exception {
        Shop shop = catalogue(true);

        assertThat(suggestions(shop, "atti")).containsExactly("Attiéké poisson");
        assertThat(suggestions(shop, "ATTIE")).containsExactly("Attiéké poisson");
        assertThat(suggestions(shop, "robe s")).containsExactly("Robe de soirée");
        assertThat(suggestions(shop, "r")).as("une lettre ne suffit pas").isEmpty();
        assertThat(suggestions(shop, "cuir"))
                .as("la description ne compte pas, le nom oui")
                .containsExactly("Sac en cuir");
        assertThat(suggestions(shop, "tissu"))
                .as("mot de la description seulement")
                .isEmpty();
        assertThat(suggestions(shop, "atieke poison"))
                .as("faute de frappe en dernier recours")
                .containsExactly("Attiéké poisson");
    }

    // ---- aides -------------------------------------------------------------------------------------------------

    /** Boutique de démonstration : sept produits, dont deux robes, un sac qui parle de robe et un produit épuisé. */
    private Shop catalogue(boolean advanced) throws Exception {
        Shop shop = shop(advanced);
        String clothes = json.readTree(send(
                                "POST",
                                "/shops/" + shop.id() + "/categories",
                                "{\"name\":\"Vêtements\"}",
                                shop.owner(),
                                ip)
                        .body())
                .get("id")
                .asString();
        product(shop, """
                {"name":"Attiéké poisson","description":"Semoule de manioc","priceAmount":1500,"status":"ACTIVE",
                 "stockQuantity":20}
                """);
        product(shop, """
                {"name":"Pagne","description":"Tissu traditionnel","priceAmount":5000,"status":"ACTIVE","stockQuantity":0}
                """);
        product(shop, """
                {"name":"Robe en wax rouge","description":"Tissu wax","priceAmount":15000,"status":"ACTIVE","categoryId":"%s",
                 "variants":[{"options":{"Taille":"M","Couleur":"Rouge"},"stockQuantity":0},
                             {"options":{"Taille":"L","Couleur":"Rouge"},"stockQuantity":4}]}
                """.formatted(clothes));
        product(shop, """
                {"name":"Robe de soirée","description":"Satin","priceAmount":30000,"status":"ACTIVE","categoryId":"%s",
                 "stockQuantity":2}
                """.formatted(clothes));
        product(shop, """
                {"name":"Sac en cuir","description":"Un sac assorti à la robe","priceAmount":12000,"status":"ACTIVE",
                 "stockQuantity":5}
                """);
        product(shop, """
                {"name":"Chaussures homme","description":"Cuir noir","priceAmount":25000,"status":"ACTIVE",
                 "stockQuantity":3}
                """);
        return shop;
    }

    private String facetCategory(Shop shop) throws Exception {
        var categories = json.readTree(send("GET", "/public/shops/" + shop.slug() + "/categories", null, null, ip)
                .body());
        return categories.get(0).get("id").asString();
    }

    /** Boutique en ligne, avec l'offre Pro (recherche avancée) ou l'offre Essentiel. */
    private Shop shop(boolean advanced) throws Exception {
        UUID account = UUID.randomUUID();
        String slug = "rech-" + UUID.randomUUID().toString().substring(0, 8);
        var created = send("POST", "/shops", """
                {"name":"Chez Ama","slug":"%s","category":"FOOD","template":"GROCERY","country":"CI"}
                """.formatted(slug), tokens.customer(account), ip);
        UUID shopId = UUID.fromString(json.readTree(created.body()).get("id").asString());
        String owner = tokens.owner(account, shopId);
        send("PUT", "/shops/" + shopId + "/legal", LEGAL, owner, ip);
        TestSubscriptions.activate(jdbc, shopId);
        if (advanced) {
            jdbc.update("""
                    insert into subscriptions.plans (code, name, max_products, max_staff, period_months)
                    values ('PRO', 'Pro', 5000, 3, 1) on conflict do nothing
                    """);
            jdbc.update("update subscriptions.subscriptions set plan_code = 'PRO' where shop_id = ?", shopId);
        }
        assertThat(send("POST", "/shops/" + shopId + "/publish", null, owner, ip)
                        .statusCode())
                .isEqualTo(200);
        return new Shop(shopId, slug, owner);
    }

    private void product(Shop shop, String body) throws Exception {
        var response = send("POST", "/shops/" + shop.id() + "/products", body, shop.owner(), ip);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        // Deux créations ne partagent jamais la même date : le tri « nouveautés » est déterministe.
        Thread.sleep(5);
    }

    private JsonNode search(Shop shop, String query) throws Exception {
        var response = get(shop, "/products/search" + (query.isEmpty() ? "" : "?" + query));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return json.readTree(response.body());
    }

    private List<String> names(Shop shop, String query) throws Exception {
        var names = new ArrayList<String>();
        search(shop, query)
                .get("items")
                .forEach(i -> names.add(i.get("product").get("name").asString()));
        assertThat(new HashSet<>(names)).as("pas de doublon").hasSameSizeAs(names);
        return names;
    }

    private List<String> suggestions(Shop shop, String q) throws Exception {
        var response = get(shop, "/products/suggest?q=" + enc(q));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        var names = new ArrayList<String>();
        json.readTree(response.body())
                .get("suggestions")
                .forEach(s -> names.add(s.get("name").asString()));
        return names;
    }

    private HttpResponse<String> get(Shop shop, String path) throws Exception {
        return send("GET", "/public/shops/" + shop.slug() + path, null, null, ip);
    }

    private static String enc(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    private HttpResponse<String> send(String method, String path, String body, String token, String clientIp)
            throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .header("X-Client-Ip", clientIp);
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
