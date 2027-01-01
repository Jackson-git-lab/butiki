package ci.butiki.commerce.shop;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Appel à Identité : {@code POST /internal/shops/{shopId}/team-invitations}, avec le secret entre services et le jeton
 * du propriétaire. Pas de nouvel essai : une invitation créée mais sans réponse se renvoie depuis l'écran.
 */
class IdentityTeam {

    record Invite(String email, String phone, String displayName, String profile, String shopName, Integer maxStaff) {}

    record Sent(UUID invitationId, String link, Instant expiresAt, boolean emailed) {}

    private static final Logger log = LoggerFactory.getLogger(IdentityTeam.class);

    private final RestClient client;
    private final ObjectMapper json;

    IdentityTeam(RestClient.Builder builder, ShopProperties properties, ObjectMapper json) {
        this(builder, properties, json, Duration.ofSeconds(2), Duration.ofSeconds(5));
    }

    IdentityTeam(
            RestClient.Builder builder,
            ShopProperties properties,
            ObjectMapper json,
            Duration connectTimeout,
            Duration readTimeout) {
        var requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(connectTimeout).build());
        requestFactory.setReadTimeout(readTimeout);
        this.client = builder.clone()
                .baseUrl(properties.identityUrl())
                .defaultHeader("X-Internal-Token", properties.internalToken())
                .requestFactory(requestFactory)
                .build();
        this.json = json;
    }

    Sent invite(UUID shopId, Invite invite) {
        try {
            Sent sent = client.post()
                    .uri("/internal/shops/{shopId}/team-invitations", shopId)
                    .headers(headers -> headers.setBearerAuth(currentAccessToken()))
                    .body(invite)
                    .retrieve()
                    .body(Sent.class);
            if (sent == null) {
                throw unavailable();
            }
            return sent;
        } catch (RestClientResponseException e) {
            throw refusal(e);
        } catch (RestClientException e) {
            // Le message peut reprendre la demande : seul le type d'erreur est journalisé.
            log.warn(
                    "Identité injoignable pour une invitation : {}",
                    e.getClass().getSimpleName());
            throw unavailable();
        }
    }

    /** Un refus métier (4xx avec un code) est rendu tel quel ; tout le reste est une indisponibilité. */
    private TeamInvitationException refusal(RestClientResponseException e) {
        if (e.getStatusCode().is4xxClientError()) {
            try {
                JsonNode problem = json.readTree(e.getResponseBodyAsString());
                JsonNode code = problem.path("code");
                if (code.isString()) {
                    JsonNode retry = problem.path("retryAfterSeconds");
                    return new TeamInvitationException(
                            e.getStatusCode().value(),
                            code.asString(),
                            problem.path("title").asString(""),
                            retry.isNumber() ? retry.asLong() : null);
                }
            } catch (JacksonException unreadable) {
                log.debug("Réponse d'Identité illisible", unreadable);
            }
        }
        log.warn("Identité a répondu {} à une invitation", e.getStatusCode().value());
        return unavailable();
    }

    private static TeamInvitationException unavailable() {
        return new TeamInvitationException(503, "team.unavailable", "Invitation momentanément impossible", null);
    }

    private static String currentAccessToken() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwt) {
            return jwt.getToken().getTokenValue();
        }
        throw new IllegalStateException("Aucun jeton d'accès à retransmettre à Identité");
    }
}
