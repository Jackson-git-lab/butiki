package ci.butiki.identity.google;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Date;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Faux Google pour les tests : un point d'échange du code et des clés publiques, sur un port libre. Chaque test dit
 * quel jeton d'identité rendre au prochain échange.
 */
final class FakeGoogle {

    static final String ISSUER = "https://accounts.google.com";
    static final String CLIENT_ID = "client-de-test.apps.googleusercontent.com";

    private final HttpServer server;
    private final RSAKey key;
    private volatile Consumer<JWTClaimsSet.Builder> nextIdToken = claims -> {};
    private volatile RSAKey signingKey;
    volatile Map<String, String> lastTokenRequest;
    volatile String lastAuthorization;

    FakeGoogle() {
        try {
            key = new RSAKeyGenerator(2048).keyID("cle-google").generate();
            signingKey = key;
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/certs", exchange -> reply(exchange, new JWKSet(key.toPublicJWK()).toString()));
        server.createContext("/token", this::token);
        server.start();
    }

    String url(String path) {
        return "http://localhost:" + server.getAddress().getPort() + path;
    }

    /** Claims du prochain jeton d'identité, ajoutés à des valeurs valides par défaut. */
    void nextIdToken(Consumer<JWTClaimsSet.Builder> claims) {
        this.nextIdToken = claims;
    }

    /** Les prochains jetons seront signés par une clé que Google ne publie pas. */
    void signWithUnknownKey() throws Exception {
        signingKey = new RSAKeyGenerator(2048).keyID("cle-google").generate();
    }

    void reset() {
        nextIdToken = claims -> {};
        signingKey = key;
    }

    private void token(HttpExchange exchange) throws IOException {
        lastAuthorization = exchange.getRequestHeaders().getFirst("Authorization");
        lastTokenRequest = form(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        Instant now = Instant.now();
        var claims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(CLIENT_ID)
                .subject("google-sub-1")
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(3600)))
                .claim("email", "awa.kone@gmail.com")
                .claim("email_verified", true)
                .claim("name", "Awa Koné");
        nextIdToken.accept(claims);
        try {
            var jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256)
                            .keyID(signingKey.getKeyID())
                            .build(),
                    claims.build());
            jwt.sign(new RSASSASigner(signingKey));
            reply(exchange, """
                    {"access_token":"jeton-google","token_type":"Bearer","expires_in":3599,
                     "scope":"openid email profile","id_token":"%s"}""".formatted(jwt.serialize()));
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    private static Map<String, String> form(String body) {
        return Arrays.stream(body.split("&"))
                .map(pair -> pair.split("=", 2))
                .collect(Collectors.toMap(
                        p -> URLDecoder.decode(p[0], StandardCharsets.UTF_8),
                        p -> p.length > 1 ? URLDecoder.decode(p[1], StandardCharsets.UTF_8) : ""));
    }

    private static void reply(HttpExchange exchange, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
