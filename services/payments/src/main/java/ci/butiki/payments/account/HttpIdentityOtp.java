package ci.butiki.payments.account;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** {@code POST /internal/shops/{shopId}/payout-number/*} d'Identité. */
class HttpIdentityOtp implements IdentityOtp {

    private final RestClient client;

    HttpIdentityOtp(URI identityUrl, String internalToken) {
        var requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(2))
                .build());
        requests.setReadTimeout(Duration.ofSeconds(10));
        this.client = RestClient.builder()
                .baseUrl(identityUrl.toString())
                .requestFactory(requests)
                .defaultHeader("X-Internal-Token", internalToken)
                .build();
    }

    @Override
    public void sendCode(UUID shopId, String accessToken, String phone, String language) {
        post(shopId, "/code", accessToken, language, Map.of("phone", phone));
    }

    @Override
    public void verifyCode(UUID shopId, String accessToken, String phone, String code) {
        post(shopId, "/code/verify", accessToken, null, Map.of("phone", phone, "code", code));
    }

    @Override
    public void notifyChange(UUID shopId, String accessToken, String previousNumber, String newMasked, URI cancelUrl) {
        post(
                shopId,
                "/notice",
                accessToken,
                null,
                Map.of(
                        "previousNumber", previousNumber,
                        "newNumberMasked", newMasked,
                        "cancelUrl", cancelUrl.toString()));
    }

    private void post(UUID shopId, String path, String accessToken, String language, Map<String, String> body) {
        try {
            client.post()
                    .uri("/internal/shops/{shopId}/payout-number" + path, shopId)
                    .headers(headers -> {
                        headers.setBearerAuth(accessToken);
                        if (language != null) {
                            headers.set(HttpHeaders.ACCEPT_LANGUAGE, language);
                        }
                    })
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException e) {
            throw rejected(e);
        } catch (RestClientException e) {
            throw new UnavailableException(e);
        }
    }

    /** Seuls les refus du code se corrigent côté commerçant ; le reste est une panne ou un mauvais réglage. */
    private static RuntimeException rejected(HttpClientErrorException e) {
        Problem problem;
        try {
            problem = e.getResponseBodyAs(Problem.class);
        } catch (RuntimeException unreadable) {
            return new UnavailableException(e);
        }
        if (problem == null || problem.code() == null) {
            return new UnavailableException(e);
        }
        return new RejectedException(e.getStatusCode().value(), problem.code(), problem.retryAfterSeconds());
    }

    private record Problem(String code, Long retryAfterSeconds) {}
}
