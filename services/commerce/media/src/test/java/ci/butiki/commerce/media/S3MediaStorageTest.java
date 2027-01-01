package ci.butiki.commerce.media;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class S3MediaStorageTest {

    /** Garage répond « Invalid payload signature » à un corps suivi d'une somme de contrôle. */
    @Test
    void sendsTheFileWithoutATrailingChecksum() throws IOException {
        var headers = new AtomicReference<Headers>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            headers.set(exchange.getRequestHeaders());
            exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            var endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
            var storage = new S3MediaStorage(new MediaProperties(
                    endpoint,
                    endpoint,
                    "garage",
                    "essai",
                    "cle",
                    "secret",
                    endpoint,
                    1,
                    1,
                    Duration.ofMinutes(1),
                    List.of(320),
                    0.8f));
            storage.write("image.webp", new byte[100], "image/webp", "public");
        } finally {
            server.stop(0);
        }

        assertThat(headers.get().getFirst("x-amz-content-sha256")).doesNotEndWith("-TRAILER");
        assertThat(headers.get().getFirst("x-amz-trailer")).isNull();
    }
}
