package ci.butiki.jekosim;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Le simulateur démarré sur un port libre, et un récepteur de webhooks à côté. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"jeko-sim.webhook.retry-delays=20ms,40ms", "jeko-sim.transfer-delay=50ms"})
abstract class SimTest {

    record Received(String event, String signature, String version, byte[] body) {}

    record Reply(int status, JsonNode body, HttpResponse<String> raw) {}

    record Key(String id, String key) {}

    record Merchant(String businessId, Key key, String secret) {}

    static final Key PARTNER = new Key("sim-partenaire", "dev-seulement-a-remplacer");
    static final String SUBSCRIPTIONS = "/partner_api/service_providers/business_webhook_subscriptions";
    static final String WEBHOOK_URL = "https://api.boutique.example/webhooks/jeko/boutique-1";

    static final BlockingQueue<Received> WEBHOOKS = new LinkedBlockingQueue<>();
    /** Statuts que le récepteur renverra, dans l'ordre ; ensuite 200. */
    static final ConcurrentLinkedQueue<Integer> ANSWERS = new ConcurrentLinkedQueue<>();

    private static final HttpServer RECEIVER = receiver();

    @LocalServerPort
    int port;

    @Autowired
    JsonMapper mapper;

    final HttpClient client =
            HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @DynamicPropertySource
    static void webhookUrl(DynamicPropertyRegistry registry) {
        registry.add(
                "jeko-sim.webhook.url",
                () -> "http://localhost:" + RECEIVER.getAddress().getPort());
    }

    @AfterEach
    void reset() throws Exception {
        post("/sim/reset", null, null);
        WEBHOOKS.clear();
        ANSWERS.clear();
    }

    private static HttpServer receiver() {
        try {
            var server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                var headers = exchange.getRequestHeaders();
                WEBHOOKS.add(new Received(
                        headers.getFirst("Jeko-Event"),
                        headers.getFirst("Jeko-Signature"),
                        headers.getFirst("Jeko-Webhook-Version"),
                        exchange.getRequestBody().readAllBytes()));
                Integer status = ANSWERS.poll();
                exchange.sendResponseHeaders(status == null ? 200 : status, -1);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    Received nextWebhook() throws InterruptedException {
        Received received = WEBHOOKS.poll(5, TimeUnit.SECONDS);
        assertThat(received).as("webhook attendu").isNotNull();
        return received;
    }

    void assertNoWebhook() throws InterruptedException {
        assertThat(WEBHOOKS.poll(300, TimeUnit.MILLISECONDS)).isNull();
    }

    JsonNode json(byte[] body) {
        return mapper.readTree(body);
    }

    Reply get(String path, Key key) throws IOException, InterruptedException {
        return send(request(path, key).GET());
    }

    Reply post(String path, Key key, Object body) throws IOException, InterruptedException {
        var publisher = body == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofByteArray(mapper.writeValueAsBytes(body));
        return send(
                request(path, key).header("Content-Type", "application/json").POST(publisher));
    }

    Reply put(String path, Key key, Object body) throws IOException, InterruptedException {
        return send(request(path, key)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofByteArray(mapper.writeValueAsBytes(body))));
    }

    Reply delete(String path, Key key) throws IOException, InterruptedException {
        return send(request(path, key).DELETE());
    }

    /** Clic sur un bouton d'une page hébergée. */
    Reply submit(String path, Map<String, String> fields) throws IOException, InterruptedException {
        String form = fields.entrySet().stream()
                .map(f -> f.getKey() + "=" + URLEncoder.encode(f.getValue(), UTF_8))
                .collect(Collectors.joining("&"));
        return send(request(path, null)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)));
    }

    void fault(Map<String, Object> fault) throws IOException, InterruptedException {
        assertThat(post("/sim/faults", null, fault).status()).isEqualTo(201);
    }

    Merchant merchant(String phone) throws IOException, InterruptedException {
        var onboarded = post("/partner_api/service_providers/business_onboarding", PARTNER, onboarding(phone));
        assertThat(onboarded.status()).isEqualTo(201);
        String businessId = onboarded.body().at("/business/id").asString();
        var key = post(
                "/partner_api/service_providers/business_api_keys",
                PARTNER,
                Map.of("merchantBusinessId", businessId, "name", "test"));
        assertThat(key.status()).isEqualTo(201);
        var subscription = post(SUBSCRIPTIONS, PARTNER, Map.of("merchantBusinessId", businessId, "url", WEBHOOK_URL));
        assertThat(subscription.status()).isEqualTo(201);
        return new Merchant(
                businessId,
                new Key(key.body().get("id").asString(), key.body().get("key").asString()),
                subscription.body().get("secret").asString());
    }

    static Map<String, Object> onboarding(String phone) {
        var owner = new java.util.HashMap<String, Object>(Map.of(
                "phone", phone,
                "firstName", "Awa",
                "lastName", "Koné",
                "sex", "F",
                "birthDate", "1990-01-15",
                "birthPlace", "Abidjan",
                "nationality", "CIV",
                "countryOfResidence", "CIV",
                "city", "Abidjan",
                "municipality", "Cocody"));
        owner.put("address", "Rue des Jardins");
        return Map.of(
                "owner",
                owner,
                "business",
                Map.of(
                        "name", "Chez <Awa>",
                        "category", "retail",
                        "categoryActivity", "clothing",
                        "address", "Rue des Jardins",
                        "city", "abidjan",
                        "municipality", "cocody",
                        "estimatedRevenueLow", 1_000_000,
                        "estimatedRevenueHigh", 2_000_000));
    }

    static Map<String, Object> paymentRequest(long cents, String reference) {
        return Map.of(
                "amountCents",
                cents,
                "currency",
                "XOF",
                "reference",
                reference,
                "paymentDetails",
                Map.of(
                        "type",
                        "redirect",
                        "data",
                        Map.of(
                                "paymentMethod", "wave",
                                "successUrl", "https://boutique.example/ok",
                                "errorUrl", "https://boutique.example/ko")));
    }

    /** Crée une demande de paiement et clique sur « Payer ». */
    String paid(Merchant merchant, long cents, String reference) throws IOException, InterruptedException {
        var created = post("/partner_api/payment_requests", merchant.key(), paymentRequest(cents, reference));
        assertThat(created.status()).isEqualTo(200);
        String id = created.body().get("id").asString();
        assertThat(submit("/sim/pay/" + id + "/pay", Map.of()).status()).isEqualTo(303);
        return id;
    }

    String contact(Merchant merchant) throws IOException, InterruptedException {
        return post(
                        "/partner_api/contacts",
                        merchant.key(),
                        Map.of(
                                "name", "Awa Koné",
                                "paymentMethod", "wave",
                                "identifier", Map.of("number", "+2250701234567")))
                .body()
                .get("id")
                .asString();
    }

    static Map<String, Object> transfer(String contactId, long cents, String reference) {
        return Map.of("contactId", contactId, "amountCents", cents, "currency", "XOF", "reference", reference);
    }

    long balance(Merchant merchant) throws IOException, InterruptedException {
        String storeId =
                get("/partner_api/stores", merchant.key()).body().at("/0/id").asString();
        return get("/partner_api/stores/" + storeId + "/balance", merchant.key())
                .body()
                .get("amount")
                .asLong();
    }

    private HttpRequest.Builder request(String path, Key key) {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(10));
        if (key != null) {
            builder.header("X-API-KEY-ID", key.id()).header("X-API-KEY", key.key());
        }
        return builder;
    }

    private Reply send(HttpRequest.Builder request) throws IOException, InterruptedException {
        var response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        boolean isJson = response.headers()
                .firstValue("Content-Type")
                .filter(type -> type.contains("json"))
                .isPresent();
        return new Reply(response.statusCode(), isJson ? mapper.readTree(response.body()) : null, response);
    }
}
