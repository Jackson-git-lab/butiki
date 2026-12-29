package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;

/** L'appel à Identité, contre un petit serveur HTTP local. */
class IdentityShopOwnersTest {

    private HttpServer identity;
    private final AtomicReference<Map<String, String>> received = new AtomicReference<>();
    private volatile int status = 204;
    private volatile String body = "";

    @BeforeEach
    void start() throws Exception {
        identity = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        identity.createContext("/", exchange -> {
            received.set(Map.of(
                    "method", exchange.getRequestMethod(),
                    "path", exchange.getRequestURI().getPath(),
                    "authorization", String.valueOf(exchange.getRequestHeaders().getFirst("Authorization")),
                    "internal", String.valueOf(exchange.getRequestHeaders().getFirst("X-Internal-Token"))));
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/problem+json");
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        identity.start();

        Jwt jwt = Jwt.withTokenValue("jeton-utilisateur")
                .header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @AfterEach
    void stop() {
        identity.stop(0);
        SecurityContextHolder.clearContext();
    }

    @Test
    void forwardsTheUserTokenAndTheInternalSecret() {
        UUID shopId = UUID.randomUUID();

        owners().claim(shopId);

        assertThat(received.get())
                .containsEntry("method", "PUT")
                .containsEntry("path", "/internal/shops/" + shopId + "/owner")
                .containsEntry("authorization", "Bearer jeton-utilisateur")
                .containsEntry("internal", "secret");
    }

    @Test
    void reportsTheShopLimit() {
        status = 409;
        body = "{\"status\":409,\"code\":\"shop.limit-reached\"}";

        assertThatThrownBy(() -> owners().claim(UUID.randomUUID()))
                .isInstanceOfSatisfying(
                        ShopRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(ShopRejectedException.Reason.LIMIT_REACHED));
    }

    @Test
    void failsWhenIdentityFails() {
        status = 503;

        assertThatThrownBy(() -> owners().claim(UUID.randomUUID())).isNotInstanceOf(ShopRejectedException.class);
    }

    private IdentityShopOwners owners() {
        String url = "http://127.0.0.1:" + identity.getAddress().getPort();
        return new IdentityShopOwners(RestClient.builder(), new ShopProperties(url, "secret", "butiki.ci"));
    }
}
