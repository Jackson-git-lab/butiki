package ci.butiki.gateway;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

/** Faux service en aval : répond 200 en renvoyant le chemin reçu et l'identifiant de corrélation. */
final class FakeService {

    private static final HttpServer SERVER = start();

    private FakeService() {}

    static String url() {
        return "http://localhost:" + SERVER.getAddress().getPort();
    }

    private static HttpServer start() {
        try {
            var server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                String correlation = exchange.getRequestHeaders().getFirst(CorrelationIdFilter.HEADER);
                byte[] body = ("path=" + exchange.getRequestURI().getPath() + " correlation=" + correlation)
                        .getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                try (var out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
