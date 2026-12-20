package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.shop.ShopRepository;
import ci.butiki.commerce.tenancy.Country;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Import CSV de produits par HTTP, avec PostgreSQL réel : simulation, mise à jour par SKU, erreurs, quota, offres. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class ProductImportTest {

    private static final String WIDE = "IMPORT_LARGE";
    private static final String SMALL = "IMPORT_PETIT";

    private static final String HEADER = "reference;nom;description;prix;stock;categorie;option;valeur\n";

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ShopRepository shops;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    /** Offres de test : inactives, pour ne pas apparaître dans la liste publique des offres. */
    private void plans() {
        for (Object[] plan : new Object[][] {{WIDE, 3000, true}, {SMALL, 5, true}}) {
            jdbc.update("""
                    insert into subscriptions.plans (code, name, max_products, max_staff, period_months, active, csv_import)
                    values (?, ?, ?, null, 1, false, ?) on conflict (code) do nothing
                    """, plan[0], plan[0], plan[1], plan[2]);
        }
    }

    private UUID shop(String planCode, Country country) {
        plans();
        UUID shopId = UUID.randomUUID();
        TestShops.create(shops, shopId, country);
        if (planCode != null) {
            jdbc.update("""
                    insert into subscriptions.subscriptions
                        (shop_id, owner_account_id, country, plan_code, status, trial_granted, current_period_start,
                         current_period_end, next_action_at)
                    values (?, ?, ?, ?, 'ACTIVE', false, now(), now() + interval '30 days', now() + interval '30 days')
                    """, shopId, UUID.randomUUID(), country.code(), planCode);
        }
        return shopId;
    }

    private String owner(UUID shopId) {
        return tokens.owner(UUID.randomUUID(), shopId);
    }

    @Test
    void simulationReportsLineByLineAndWritesNothing() throws Exception {
        UUID shopId = shop(WIDE, Country.CI);
        String csv = HEADER
                + "ROBE-WAX;Robe en wax;Coupe droite;15 000;8;Robes;;\n"
                + "TEE-01;T-shirt;Coton;6500;5;Hauts;Taille;M\n"
                + "TEE-01;;;;12;;Taille;L\n"
                + "BAD;X;;abc;;;;\n";

        var response = upload(owner(shopId), shopId, csv, true);

        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode report = json.readTree(response.body());
        assertThat(report.get("dryRun").asBoolean()).isTrue();
        assertThat(report.get("created").asInt()).isEqualTo(2);
        assertThat(report.get("failed").asInt()).isEqualTo(1);
        assertThat(report.get("categoriesCreated"))
                .extracting(JsonNode::asString)
                .containsExactly("Robes", "Hauts");
        JsonNode bad = report.get("lines").get(3);
        assertThat(bad.get("line").asInt()).isEqualTo(5);
        assertThat(bad.get("status").asString()).isEqualTo("ERROR");
        assertThat(bad.get("errors"))
                .extracting(e -> e.get("column").asString())
                .containsExactly("name", "price");
        assertThat(bad.get("errors").get(1).get("code").asString()).isEqualTo("invalid-number");

        assertThat(count(shopId, owner(shopId))).isZero();
        assertThat(get("/categories", owner(shopId), shopId).body()).isEqualTo("[]");
    }

    @Test
    void importCreatesUpdatesBySkuAndNeverDuplicates() throws Exception {
        UUID shopId = shop(WIDE, Country.CI);
        String token = owner(shopId);
        String csv = HEADER
                + "ROBE-WAX;Robe en wax;Coupe droite;15 000;8;Robes;;\n"
                + "TEE-01;T-shirt;Coton;6500;5;Hauts;Taille;M\n"
                + "TEE-01;;;;12;;Taille;L\n";

        JsonNode first = json.readTree(upload(token, shopId, csv, false).body());
        assertThat(first.get("created").asInt()).isEqualTo(2);
        assertThat(first.get("lines")).allMatch(l -> l.get("status").asString().equals("CREATED"));
        assertThat(count(shopId, token)).isEqualTo(2);

        JsonNode robe = findProduct(shopId, token, "Robe");
        assertThat(robe.get("sku").asString()).isEqualTo("ROBE-WAX");
        assertThat(robe.get("status").asString()).isEqualTo("DRAFT");
        assertThat(robe.get("priceAmount").asLong()).isEqualTo(15000);
        assertThat(robe.get("currency").asString()).isEqualTo("XOF");
        assertThat(robe.get("stockQuantity").asInt()).isEqualTo(8);
        JsonNode tee = findProduct(shopId, token, "T-shirt");
        assertThat(tee.get("variants")).hasSize(2);
        assertThat(tee.get("stockQuantity").asInt()).isEqualTo(17);
        String teeVariantId = tee.get("variants").get(0).get("id").asString();
        long events =
                jdbc.queryForObject("select count(*) from catalog.outbox_events where shop_id = ?", Long.class, shopId);

        // Même fichier : rien ne change, rien n'est dupliqué, aucun événement de plus.
        JsonNode again = json.readTree(upload(token, shopId, csv, false).body());
        assertThat(again.get("unchanged").asInt()).isEqualTo(2);
        assertThat(again.get("created").asInt()).isZero();
        assertThat(count(shopId, token)).isEqualTo(2);
        assertThat(jdbc.queryForObject(
                        "select count(*) from catalog.outbox_events where shop_id = ?", Long.class, shopId))
                .isEqualTo(events);

        // Le commerçant publie le produit, puis réimporte avec un autre prix et un autre stock.
        String put = """
                {"name":"Robe en wax","description":"Coupe droite","priceAmount":15000,"status":"ACTIVE","compareAtAmount":20000,
                 "attributes":{"Matière":"Wax"},"version":%d,"stockQuantity":8}
                """.formatted(robe.get("version").asLong());
        assertThat(send("PUT", "/products/" + robe.get("id").asString(), put, token, shopId)
                        .statusCode())
                .isEqualTo(200);
        String changed = HEADER
                + "robe-wax;Robe en wax;;18 000;3;Robes;;\n"
                + "TEE-01;T-shirt;Coton;6500;5;Hauts;Taille;M\n"
                + "TEE-01;;;;20;;Taille;L\n"
                + "TEE-01;;;;4;;Taille;XL\n";
        JsonNode updated = json.readTree(upload(token, shopId, changed, false).body());
        assertThat(updated.get("updated").asInt()).isEqualTo(2);
        assertThat(count(shopId, token)).isEqualTo(2);

        JsonNode robeAfter = findProduct(shopId, token, "Robe");
        assertThat(robeAfter.get("priceAmount").asLong()).isEqualTo(18000);
        assertThat(robeAfter.get("stockQuantity").asInt()).isEqualTo(3);
        assertThat(robeAfter.get("status").asString())
                .as("le statut n'est pas dans le fichier")
                .isEqualTo("ACTIVE");
        assertThat(robeAfter.get("compareAtAmount").asLong()).isEqualTo(20000);
        assertThat(robeAfter.get("attributes").get("Matière").asString()).isEqualTo("Wax");
        assertThat(robeAfter.get("description").asString())
                .as("cellule vide : inchangé")
                .isEqualTo("Coupe droite");
        JsonNode teeAfter = findProduct(shopId, token, "T-shirt");
        assertThat(teeAfter.get("variants")).hasSize(3);
        assertThat(teeAfter.get("variants").get(0).get("id").asString())
                .as("une variante reconnue garde son identifiant")
                .isEqualTo(teeVariantId);
        assertThat(teeAfter.get("stockQuantity").asInt()).isEqualTo(29);
    }

    @Test
    void validLinesAreImportedAndInvalidOnesReportedWithTheirNumber() throws Exception {
        UUID shopId = shop(WIDE, Country.CI);
        String token = owner(shopId);
        String csv = HEADER
                + "OK-1;Robe;;1500;1;;;\n"
                + "KO-1;R;;1500;1;;;\n"
                + "OK-2;Pagne;;2000;;;;\n"
                + "KO-2;Jupe;;-5;1;;;\n"
                + "KO-3;Jupe;;1500;-1;;;\n"
                + ";Jupe;;1500;1;;;\n";

        JsonNode report = json.readTree(upload(token, shopId, csv, false).body());

        assertThat(report.get("created").asInt()).isEqualTo(2);
        assertThat(report.get("failed").asInt()).isEqualTo(4);
        assertThat(report.get("lines"))
                .extracting(l -> l.get("line").asInt() + ":" + l.get("status").asString())
                .containsExactly("2:CREATED", "3:ERROR", "4:CREATED", "5:ERROR", "6:ERROR", "7:ERROR");
        assertThat(count(shopId, token)).isEqualTo(2);
    }

    @Test
    void specialCharactersSurviveAndFormulasAreRefused() throws Exception {
        UUID shopId = shop(WIDE, Country.CI);
        String token = owner(shopId);
        String csv = HEADER
                + "ACC-1;\"Pagne « Dà », wax\";\"Ligne 1\nLigne \"\"2\"\"; fin\";1500;1;Été;;\n"
                + "F-1;=HYPERLINK(\"http://pirate.test\");;1500;1;;;\n"
                + "F-2;Robe;@SUM(1+1);1500;1;;;\n"
                + "F-3;Robe;;1500;1;+cmd;;\n";

        JsonNode report = json.readTree(upload(token, shopId, csv, false).body());

        assertThat(report.get("created").asInt()).isEqualTo(1);
        assertThat(report.get("lines"))
                .extracting(l -> l.get("status").asString())
                .containsExactly("CREATED", "ERROR", "ERROR", "ERROR");
        assertThat(report.get("lines").get(1).get("errors").get(0).get("code").asString())
                .isEqualTo("formula");
        JsonNode product = findProduct(shopId, token, "Pagne");
        assertThat(product.get("name").asString()).isEqualTo("Pagne « Dà », wax");
        assertThat(product.get("description").asString()).isEqualTo("Ligne 1\nLigne \"2\"; fin");
        assertThat(json.readTree(get("/categories", token, shopId).body())
                        .get(0)
                        .get("name")
                        .asString())
                .isEqualTo("Été");
    }

    @Test
    void readsBomCommaSeparatorEnglishHeadersAndDoubledSemicolons() throws Exception {
        UUID shopId = shop(WIDE, Country.CI);
        String token = owner(shopId);
        String semicolons = "\uFEFFreference;nom;description;prix;stock\r\nA1;Robe;;1500;;;;\r\nA2;Pagne;;;2000\r\n";
        JsonNode first = json.readTree(upload(token, shopId, semicolons, false).body());
        assertThat(first.get("created").asInt()).isEqualTo(1);
        assertThat(first.get("lines").get(1).get("errors").get(0).get("column").asString())
                .isEqualTo("price");

        String commas = "SKU,Name,Price,Stock\nC1,Chemise,\"1,500\",4\nC2,Short,2500,\n";
        JsonNode second = json.readTree(upload(token, shopId, commas, false).body());
        assertThat(second.get("created").asInt()).isEqualTo(2);
        assertThat(findProduct(shopId, token, "Chemise").get("priceAmount").asLong())
                .isEqualTo(1500);
    }

    @Test
    void pricesFollowTheMinorUnitOfTheShopCurrency() throws Exception {
        UUID shopId = shop(WIDE, Country.GM);
        String token = owner(shopId);

        JsonNode report = json.readTree(upload(token, shopId, "sku;nom;prix\nG1;Robe;12,5\nG2;Pagne;1.234,56\n", false)
                .body());

        assertThat(report.get("created").asInt()).isEqualTo(2);
        assertThat(findProduct(shopId, token, "Robe").get("priceAmount").asLong())
                .isEqualTo(1250);
        assertThat(findProduct(shopId, token, "Pagne").get("priceAmount").asLong())
                .isEqualTo(123456);
        assertThat(findProduct(shopId, token, "Robe").get("currency").asString())
                .isEqualTo("GMD");
    }

    @Test
    void refusesMoreNewProductsThanThePlanAllowsAndSaysHowManyFit() throws Exception {
        UUID shopId = shop(SMALL, Country.CI);
        String token = owner(shopId);
        StringBuilder csv = new StringBuilder(HEADER);
        for (int i = 1; i <= 3; i++) {
            csv.append("S").append(i).append(";Produit ").append(i).append(";;1000;1;;;\n");
        }
        assertThat(upload(token, shopId, csv.toString(), false).statusCode()).isEqualTo(200);

        // 2 places restantes ; 3 nouveaux produits dont aucun ne tient, même en simulation.
        String tooMany = HEADER
                + "N1;Nouveau 1;;1000;1;;;\nN2;Nouveau 2;;1000;1;;;\nN3;Nouveau 3;;1000;1;;;\nS1;Produit 1;;1200;1;;;\n";
        for (boolean dryRun : new boolean[] {true, false}) {
            var refused = upload(token, shopId, tooMany, dryRun);
            assertThat(refused.statusCode()).isEqualTo(409);
            JsonNode problem = json.readTree(refused.body());
            assertThat(problem.get("code").asString()).isEqualTo("catalog.quota-reached");
            assertThat(problem.get("remaining").asInt()).isEqualTo(2);
            assertThat(problem.get("requested").asInt()).isEqualTo(3);
        }
        assertThat(count(shopId, token)).isEqualTo(3);

        // Les mises à jour ne comptent pas dans le plafond.
        String fits = HEADER + "N1;Nouveau 1;;1000;1;;;\nN2;Nouveau 2;;1000;1;;;\nS1;Produit 1;;1200;1;;;\n";
        JsonNode report = json.readTree(upload(token, shopId, fits, false).body());
        assertThat(report.get("created").asInt()).isEqualTo(2);
        assertThat(report.get("updated").asInt()).isEqualTo(1);
        assertThat(count(shopId, token)).isEqualTo(5);
    }

    @Test
    void refusesFilesThatAreTooBigTooLongOrNotCsv() throws Exception {
        UUID shopId = shop(WIDE, Country.CI);
        String token = owner(shopId);

        byte[] big = ("sku;nom;prix\nA;Robe;1500\n" + ";".repeat(2 * 1024 * 1024)).getBytes(StandardCharsets.UTF_8);
        var tooBig = upload(token, shopId, big, false);
        assertThat(tooBig.statusCode()).isEqualTo(413);
        assertThat(tooBig.body()).contains("\"code\":\"import.too-large\"");

        StringBuilder rows = new StringBuilder("sku;nom;prix\n");
        for (int i = 0; i < 2001; i++) {
            rows.append("R").append(i).append(";P;1\n");
        }
        var tooLong = upload(token, shopId, rows.toString(), false);
        assertThat(tooLong.statusCode()).isEqualTo(400);
        assertThat(tooLong.body()).contains("\"code\":\"import.too-many-rows\"");

        var noColumns = upload(token, shopId, "nom;prix\nRobe;1500\n", false);
        assertThat(noColumns.statusCode()).isEqualTo(400);
        assertThat(noColumns.body()).contains("\"code\":\"import.missing-columns\"");

        var latin1 = upload(token, shopId, "sku;nom;prix\nA;Robé;1500\n".getBytes(StandardCharsets.ISO_8859_1), false);
        assertThat(latin1.statusCode()).isEqualTo(400);
        assertThat(latin1.body()).contains("\"code\":\"import.invalid-encoding\"");

        assertThat(count(shopId, token)).isZero();
    }

    @Test
    void eachShopOnlySeesAndUpdatesItsOwnProducts() throws Exception {
        UUID shopA = shop(WIDE, Country.CI);
        UUID shopB = shop(WIDE, Country.CI);
        String tokenA = owner(shopA);
        String tokenB = owner(shopB);

        upload(tokenA, shopA, "sku;nom;prix\nROBE;Robe de A;1500\n", false);
        JsonNode inB = json.readTree(upload(tokenB, shopB, "sku;nom;prix\nROBE;Robe de B;2500\n", false)
                .body());

        assertThat(inB.get("created").asInt())
                .as("même SKU, autre boutique : un nouveau produit")
                .isEqualTo(1);
        assertThat(findProduct(shopA, tokenA, "Robe").get("name").asString()).isEqualTo("Robe de A");
        assertThat(findProduct(shopB, tokenB, "Robe").get("priceAmount").asLong())
                .isEqualTo(2500);

        // Le jeton de A ne peut pas importer chez B.
        assertThat(upload(tokenA, shopB, "sku;nom;prix\nX;Intrus;1\n", false).statusCode())
                .isEqualTo(403);
        assertThat(count(shopB, tokenB)).isEqualTo(1);
    }

    @Test
    void plansWithoutImportTrialShopsAndStaffAreRefused() throws Exception {
        UUID essential = shop("ESSENTIEL", Country.CI);
        UUID trial = shop(null, Country.CI);
        UUID pro = shop(WIDE, Country.CI);

        for (UUID shopId : new UUID[] {essential, trial}) {
            var refused = upload(owner(shopId), shopId, "sku;nom;prix\nA;Robe;1500\n", false);
            assertThat(refused.statusCode()).isEqualTo(403);
            assertThat(json.readTree(refused.body()).get("code").asString()).isEqualTo("plan.feature-unavailable");
            assertThat(get("/products/import/template.csv", owner(shopId), shopId)
                            .statusCode())
                    .isEqualTo(403);
            assertThat(count(shopId, owner(shopId))).isZero();
        }

        var staff = upload(tokens.staff(UUID.randomUUID(), pro), pro, "sku;nom;prix\nA;Robe;1500\n", false);
        assertThat(staff.statusCode()).isEqualTo(403);
        assertThat(staff.body()).doesNotContain("plan.feature-unavailable");
        assertThat(upload(tokens.customer(UUID.randomUUID()), pro, "sku;nom;prix\nA;Robe;1500\n", false)
                        .statusCode())
                .isEqualTo(403);
    }

    @Test
    void templateIsADownloadableCsvTheImportReadsBack() throws Exception {
        UUID shopId = shop(WIDE, Country.CI);
        String token = owner(shopId);

        var template = get("/products/import/template.csv", token, shopId);

        assertThat(template.statusCode()).isEqualTo(200);
        assertThat(template.headers().firstValue("Content-Type"))
                .hasValueSatisfying(v -> assertThat(v).startsWith("text/csv"));
        assertThat(template.headers().firstValue("Content-Disposition"))
                .hasValueSatisfying(v -> assertThat(v).contains("attachment", "modele-import-produits.csv"));
        assertThat(template.body())
                .startsWith("\uFEFFreference;nom;description;prix;stock;categorie;option;valeur;image");

        JsonNode report =
                json.readTree(upload(token, shopId, template.body(), true).body());
        assertThat(report.get("failed").asInt()).isZero();
        assertThat(report.get("created").asInt()).isEqualTo(2);
    }

    private long count(UUID shopId, String token) throws Exception {
        return json.readTree(get("/products?size=100", token, shopId).body())
                .get("totalItems")
                .asLong();
    }

    private JsonNode findProduct(UUID shopId, String token, String name) throws Exception {
        JsonNode page =
                json.readTree(get("/products?size=100&q=" + name, token, shopId).body());
        assertThat(page.get("items")).hasSize(1);
        return json.readTree(
                get("/products/" + page.get("items").get(0).get("id").asString(), token, shopId)
                        .body());
    }

    private HttpResponse<String> get(String path, String token, UUID shop) throws Exception {
        return send("GET", path, null, token, shop);
    }

    private HttpResponse<String> send(String method, String path, String body, String token, UUID shop)
            throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/shops/" + shop + path))
                .header("Authorization", "Bearer " + token)
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> upload(String token, UUID shop, String csv, boolean dryRun) throws Exception {
        return upload(token, shop, csv.getBytes(StandardCharsets.UTF_8), dryRun);
    }

    private HttpResponse<String> upload(String token, UUID shop, byte[] file, boolean dryRun) throws Exception {
        String boundary = "----butiki" + UUID.randomUUID();
        var body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"produits.csv\"\r\n"
                        + "Content-Type: text/csv\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8));
        body.write(file);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        var request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/shops/" + shop + "/products/import?dryRun=" + dryRun))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
