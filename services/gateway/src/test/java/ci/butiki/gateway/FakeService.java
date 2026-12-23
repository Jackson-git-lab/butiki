package ci.butiki.gateway;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Faux service en aval : répond 200 en renvoyant le chemin, le contexte de trace, l'adresse du client et l'identifiant de corrélation reçus. */
final class FakeService {

    private static final Map<String, HttpServer> SERVERS = new ConcurrentHashMap<>();

    private FakeService() {}

    /** Une adresse sans nom, pour les tests qui ne regardent pas quel service répond. */
    static String url() {
        return url("service");
    }

    /** Une adresse par service, qui ajoute son nom à la réponse pour vérifier le routage. */
    static String url(String name) {
        return "http://localhost:"
                + SERVERS.computeIfAbsent(name, FakeService::start).getAddress().getPort();
    }

    private static HttpServer start(String name) {
        try {
            var server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                String correlation = exchange.getRequestHeaders().getFirst(CorrelationIdFilter.HEADER);
                String traceparent = exchange.getRequestHeaders().getFirst("traceparent");
                String clientIp = exchange.getRequestHeaders().getFirst(ClientIpFilter.HEADER);
                byte[] body = ("path=" + exchange.getRequestURI().getPath() + " traceparent=" + traceparent + " client="
                                + clientIp + " correlation=" + correlation + " service=" + name)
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
