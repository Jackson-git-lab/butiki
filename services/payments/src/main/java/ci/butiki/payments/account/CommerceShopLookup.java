package ci.butiki.payments.account;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** {@code GET /shops/{shopId}} de Commerce, avec le jeton de l'utilisateur. */
class CommerceShopLookup implements ShopLookup {

    private final RestClient client;

    CommerceShopLookup(URI commerceUrl) {
        var requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(2))
                .build());
        requests.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder()
                .baseUrl(commerceUrl.toString())
                .requestFactory(requests)
                .build();
    }

    @Override
    public Shop find(UUID shopId, String accessToken) {
        try {
            Shop shop = client.get()
                    .uri("/shops/{shopId}", shopId)
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .retrieve()
                    .body(Shop.class);
            if (shop == null || shop.country() == null) {
                throw new UnavailableException(null);
            }
            return shop;
        } catch (RestClientException e) {
            throw new UnavailableException(e);
        }
    }
}
