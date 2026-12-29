package ci.butiki.commerce.privacy;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** {@code GET /internal/me/subject} d'Identité, avec le secret entre services et le jeton de l'utilisateur. */
@Component
class HttpSubjectLookup implements SubjectLookup {

    private final RestClient client;

    HttpSubjectLookup(
            @Value("${butiki.shop.identity-url}") URI identityUrl,
            @Value("${butiki.shop.internal-token}") String internalToken) {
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
    public Subject current(String accessToken) {
        try {
            return client.get()
                    .uri("/internal/me/subject?part=ORDERS")
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .retrieve()
                    .body(Subject.class);
        } catch (HttpClientErrorException e) {
            throw refused(e);
        } catch (RestClientException e) {
            throw new UnavailableException(e);
        }
    }

    /** Seuls les refus que l'utilisateur peut lever sont transmis ; le reste est une panne ou un mauvais réglage. */
    private static RuntimeException refused(HttpClientErrorException e) {
        Problem problem;
        try {
            problem = e.getResponseBodyAs(Problem.class);
        } catch (RuntimeException unreadable) {
            return new UnavailableException(e);
        }
        if (problem == null || problem.code() == null) {
            return new UnavailableException(e);
        }
        return new RefusedException(e.getStatusCode().value(), problem.code(), problem.retryAfterSeconds());
    }

    private record Problem(String code, Long retryAfterSeconds) {}
}
