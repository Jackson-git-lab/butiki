package ci.butiki.commerce.privacy;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** {@code GET /internal/privacy/requests/{id}/subject} d'Identité, avec le secret entre services. */
@Component
class HttpErasureSubjects implements ErasureSubjects {

    private final RestClient client;

    HttpErasureSubjects(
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
    public Optional<SubjectLookup.Subject> find(UUID requestId) {
        try {
            return Optional.of(client.get()
                    .uri("/internal/privacy/requests/{id}/subject", requestId)
                    .retrieve()
                    .body(SubjectLookup.Subject.class));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            throw new SubjectLookup.UnavailableException(e);
        }
    }
}
