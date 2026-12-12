package ci.butiki.notifications.sms;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

/**
 * Jeton d'accès à l'API d'Orange (OAuth 2.0, {@code client_credentials}). Le jeton est gardé jusqu'à une minute avant
 * son expiration ; {@link #invalidate()} force un nouveau jeton (réponse 401).
 */
class OrangeTokenClient {

    private static final Duration MARGIN = Duration.ofSeconds(60);

    private final RestClient client;
    private final String clientId;
    private final String clientSecret;
    private final Clock clock;

    private String token;
    private Instant expiresAt = Instant.MIN;

    OrangeTokenClient(RestClient client, String clientId, String clientSecret, Clock clock) {
        this.client = client;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.clock = clock;
    }

    synchronized String token() {
        if (token == null || !clock.instant().isBefore(expiresAt)) {
            refresh();
        }
        return token;
    }

    synchronized void invalidate() {
        token = null;
    }

    private void refresh() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        try {
            JsonNode response = client.post()
                    .uri("/oauth/v3/token")
                    .headers(headers -> headers.setBasicAuth(clientId, clientSecret))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(form)
                    .retrieve()
                    .body(JsonNode.class);
            String accessToken =
                    response == null ? "" : response.path("access_token").asString("");
            if (accessToken.isBlank()) {
                throw new ProviderUnavailableException("oauth-empty");
            }
            token = accessToken;
            expiresAt = clock.instant()
                    .plusSeconds(response.path("expires_in").asLong(3600))
                    .minus(MARGIN);
        } catch (RestClientException e) {
            token = null;
            throw new ProviderUnavailableException("oauth-failed", e);
        }
    }
}
