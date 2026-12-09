package ci.butiki.commerce.shop;

import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;

/**
 * Appel à Identité : {@code PUT /internal/shops/{shopId}/owner}, avec le secret partagé entre services et le jeton
 * de l'utilisateur. Identité lit le compte dans ce jeton.
 */
class IdentityShopOwners implements ShopOwners {

    private final RestClient client;

    IdentityShopOwners(RestClient.Builder builder, ShopProperties properties) {
        var requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        // La boutique attend dans une transaction ouverte : ne pas la garder longtemps si Identité ne répond pas.
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.client = builder.clone()
                .baseUrl(properties.identityUrl())
                .defaultHeader("X-Internal-Token", properties.internalToken())
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public void claim(UUID shopId) {
        client.put()
                .uri("/internal/shops/{shopId}/owner", shopId)
                .headers(headers -> headers.setBearerAuth(currentAccessToken()))
                .retrieve()
                .onStatus(status -> status.value() == HttpStatus.CONFLICT.value(), (request, response) -> {
                    if (body(response.getBody()).contains("shop.limit-reached")) {
                        throw new ShopRejectedException(ShopRejectedException.Reason.LIMIT_REACHED);
                    }
                    // Identifiant tout neuf déjà possédé par un autre compte : ne doit pas arriver.
                    throw new IllegalStateException("Boutique " + shopId + " déjà attribuée à un autre compte");
                })
                .toBodilessEntity();
    }

    private static String currentAccessToken() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwt) {
            return jwt.getToken().getTokenValue();
        }
        throw new IllegalStateException("Aucun jeton d'accès à retransmettre à Identité");
    }

    private static String body(InputStream in) throws IOException {
        return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
}
