package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ci.butiki.commerce.media.MediaStorage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Envoi d'une image de bout en bout, avec PostgreSQL réel et un stockage en mémoire à la place de Garage. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class, MediaTest.Storage.class})
class MediaTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Storage {
        static final Map<String, byte[]> FILES = new ConcurrentHashMap<>();

        @Bean
        @Primary
        MediaStorage inMemoryMediaStorage() {
            return new MediaStorage() {
                @Override
                public URI presignUpload(String key, String contentType, long contentLength, Duration ttl) {
                    return URI.create("http://s3.test/" + key);
                }

                @Override
                public Optional<Long> size(String key) {
                    return Optional.ofNullable(FILES.get(key)).map(b -> (long) b.length);
                }

                @Override
                public byte[] read(String key) {
                    return FILES.get(key);
                }

                @Override
                public void write(String key, byte[] content, String contentType, String cacheControl) {
                    FILES.put(key, content);
                }

                @Override
                public void delete(String key) {
                    FILES.remove(key);
                }

                @Override
                public List<String> keys(String prefix) {
                    return FILES.keySet().stream()
                            .filter(key -> key.startsWith(prefix))
                            .toList();
                }
            };
        }
    }

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();
    private final UUID shopId = UUID.randomUUID();

    @Test
    void uploadedImageBecomesReadyWithItsSizes() throws Exception {
        String token = tokens.owner(UUID.randomUUID(), shopId);
        byte[] png = png(700, 350);

        var started = send("POST", "", "{\"contentType\":\"image/png\",\"sizeBytes\":" + png.length + "}", token);
        assertThat(started.statusCode()).isEqualTo(201);
        String mediaId = json.readTree(started.body()).get("mediaId").asString();

        // Ce que ferait le navigateur avec l'URL signée.
        Storage.FILES.put("shops/" + shopId + "/media/" + mediaId + "/original", png);
        assertThat(send("POST", "/" + mediaId + "/complete", null, token).statusCode())
                .isEqualTo(202);

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            JsonNode media =
                    json.readTree(send("GET", "/" + mediaId, null, token).body());
            assertThat(media.get("status").asString()).isEqualTo("READY");
            assertThat(media.get("sizes")).hasSize(2);
            assertThat(media.get("srcset").asString()).contains("/v1/320.webp 320w");
            assertThat(Storage.FILES).doesNotContainKey("shops/" + shopId + "/media/" + mediaId + "/original");
        });

        var otherShop = UUID.randomUUID();
        var completeRequest = HttpRequest.newBuilder(URI.create(
                        "http://localhost:" + port + "/shops/" + otherShop + "/media/" + mediaId + "/complete"))
                .header("Authorization", "Bearer " + tokens.owner(UUID.randomUUID(), otherShop))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        assertThat(http.send(completeRequest, HttpResponse.BodyHandlers.ofString())
                        .statusCode())
                .as("impossible à confirmer depuis une autre boutique")
                .isEqualTo(404);
        var request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/shops/" + otherShop + "/media/" + mediaId))
                .header("Authorization", "Bearer " + tokens.owner(UUID.randomUUID(), otherShop))
                .GET()
                .build();
        assertThat(http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode())
                .as("invisible depuis une autre boutique")
                .isEqualTo(404);
    }

    @Test
    void refusesUnsupportedTypes() throws Exception {
        var refused = send(
                "POST",
                "",
                "{\"contentType\":\"image/gif\",\"sizeBytes\":10}",
                tokens.owner(UUID.randomUUID(), shopId));

        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(refused.body()).contains("\"code\":\"media.unsupported-type\"");
    }

    private static byte[] png(int width, int height) throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/shops/" + shopId + "/media" + path))
                .header("Authorization", "Bearer " + token)
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
