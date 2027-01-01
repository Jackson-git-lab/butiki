package ci.butiki.commerce.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class S3InvoiceStorageTest {

    /** Garage répond « Invalid payload signature » à un corps suivi d'une somme de contrôle. */
    @Test
    void sendsTheInvoiceWithoutATrailingChecksum() throws IOException {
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
            var storage = new S3InvoiceStorage(new InvoiceProperties(
                    endpoint,
                    "garage",
                    "essai",
                    "cle",
                    "secret",
                    Duration.ofMinutes(1),
                    new InvoiceProperties.Seller("a", "b", "c", "d", "e", true)));
            storage.write("facture.pdf", new byte[100]);
        } finally {
            server.stop(0);
        }

        assertThat(headers.get().getFirst("x-amz-content-sha256")).doesNotEndWith("-TRAILER");
        assertThat(headers.get().getFirst("x-amz-trailer")).isNull();
    }
}
