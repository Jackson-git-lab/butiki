package ci.butiki.gateway;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

/** Faux service en aval : répond 200 en renvoyant le chemin, le contexte de trace, l'adresse du client et l'identifiant de corrélation reçus. */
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
                String traceparent = exchange.getRequestHeaders().getFirst("traceparent");
                String clientIp = exchange.getRequestHeaders().getFirst(ClientIpFilter.HEADER);
                byte[] body = ("path=" + exchange.getRequestURI().getPath() + " traceparent=" + traceparent + " client="
                                + clientIp + " correlation=" + correlation)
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
