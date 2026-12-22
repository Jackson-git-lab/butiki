package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.catalog.ImportImages.Problem;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Téléchargement puis stockage, avec un serveur local et un stockage factice : jamais le vrai réseau. */
class ImportImagesTest {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1, 2, 3};

    private final UUID shop = UUID.randomUUID();
    private final List<byte[]> stored = new CopyOnWriteArrayList<>();
    private HttpServer server;
    private int port;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        port = server.getAddress().getPort();
        server.createContext("/ok", ex -> {
            ex.sendResponseHeaders(200, JPEG.length);
            ex.getResponseBody().write(JPEG);
            ex.close();
        });
        server.createContext("/gros", ex -> {
            ex.sendResponseHeaders(200, 100_000);
            ex.getResponseBody().write(new byte[100_000]);
            ex.close();
        });
        server.createContext("/mauvais", ex -> {
            ex.sendResponseHeaders(200, 3);
            ex.getResponseBody().write(new byte[3]);
            ex.close();
        });
        server.createContext("/introuvable", ex -> {
            ex.sendResponseHeaders(404, -1);
            ex.close();
        });
        server.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(4));
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private ImportImageProperties properties(boolean enabled, int perProduct, int perImport) {
        return new ImportImageProperties(
                enabled,
                true,
                List.of(),
                10_000,
                Duration.ofSeconds(10),
                Duration.ofSeconds(10),
                Duration.ofSeconds(60),
                3,
                perProduct,
                perImport,
                2,
                List.of(port));
    }

    private ImportImages images(ImportImageProperties properties, ImageIntake intake) {
        var fetcher =
                new ImageFetcher(properties, host -> new InetAddress[] {InetAddress.getLoopbackAddress()}, a -> true);
        return new ImportImages(properties, fetcher, intake);
    }

    private ImageIntake intake() {
        return (shopId, content) -> {
            assertThat(shopId).isEqualTo(shop);
            if (content.length == 3) {
                throw new ImageIntake.Rejected(false);
            }
            if (content.length > 50_000) {
                throw new ImageIntake.Rejected(true);
            }
            stored.add(content);
            return new ProductImage(UUID.randomUUID(), "https://img.butiki.ci/" + stored.size() + ".webp", null);
        };
    }

    private ImportPlan.Product product(String sku, String... paths) {
        var refs = new ArrayList<ImportPlan.ImageRef>();
        for (int i = 0; i < paths.length; i++) {
            refs.add(new ImportPlan.ImageRef(i + 2, "http://exemple.test:" + port + paths[i]));
        }
        return new ImportPlan.Product(sku, "Robe", null, 1, null, null, List.of(), List.of(2), refs);
    }

    @Test
    void storesDownloadedImagesInOrder() {
        var images = images(properties(true, 8, 200), intake());

        var result = images.importFor(shop, List.of(product("A", "/ok", "/ok")));

        assertThat(result.problems()).isEmpty();
        assertThat(result.bySku().get("a")).hasSize(2);
        assertThat(stored).hasSize(2);
    }

    @Test
    void reportsEachFailureWithAGenericCodeAndKeepsTheOthers() {
        var images = images(properties(true, 8, 200), intake());

        var result = images.importFor(shop, List.of(product("A", "/ok", "/introuvable", "/mauvais", "/gros")));

        assertThat(result.bySku().get("a")).hasSize(1);
        assertThat(result.problems())
                .containsExactlyInAnyOrder(
                        new Problem(3, "image-unreachable"),
                        new Problem(4, "image-invalid"),
                        new Problem(5, "image-too-large"));
    }

    @Test
    void failuresDoNotMentionTheNetwork() {
        for (String code :
                List.of("image-blocked", "image-too-large", "image-unreachable", "image-invalid", "image-limit")) {
            assertThat(ImportImages.message(code)).doesNotContain("127.", "10.", "localhost", "169.254");
        }
    }

    @Test
    void limitsImagesPerProductAndPerImport() {
        var images = images(properties(true, 2, 3), intake());

        var result = images.importFor(shop, List.of(product("A", "/ok", "/ok", "/ok"), product("B", "/ok", "/ok")));

        assertThat(result.bySku().get("a")).hasSize(2);
        assertThat(result.bySku().get("b")).hasSize(1);
        assertThat(result.problems())
                .extracting(Problem::code)
                .containsOnly("image-limit")
                .hasSize(2);
        assertThat(stored).hasSize(3);
    }

    @Test
    void imagesAreUnavailableWhenDisabledOrWithoutStorage() {
        assertThat(images(properties(true, 8, 200), intake()).available()).isTrue();
        assertThat(images(properties(false, 8, 200), intake()).available()).isFalse();
        assertThat(images(properties(true, 8, 200), null).available()).isFalse();
    }

    @Test
    void checkOnlyLooksAtTheShapeOfTheAddress() {
        var images = images(properties(true, 8, 200), intake());

        assertThat(images.check("http://exemple.test:" + port + "/ok")).isNull();
        assertThat(images.check("ftp://exemple.test/a.jpg")).isEqualTo("image-blocked");
        assertThat(images.check("pas une adresse")).isEqualTo("image-invalid");
        assertThat(stored).isEmpty();
    }
}
