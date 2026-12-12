package ci.butiki.notifications.sms;

import ci.butiki.notifications.SendResult;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.ratelimiter.RateLimiter;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

/**
 * SMS par l'API d'Orange Côte d'Ivoire ({@code POST /smsmessaging/v1/outbound/{senderAddress}/requests}).
 *
 * <p>Protections : débit limité à ce que l'offre autorise (5 SMS/s, pour cette instance seulement) et circuit
 * breaker. Quand l'une ou l'autre refuse, rien n'est envoyé et l'essai ne compte pas. Un 401 provoque un seul
 * renouvellement du jeton. Classement des erreurs : 5xx, 429, 401 persistant, 403 (solde, droits), délai dépassé :
 * passagères ; autres 4xx (numéro invalide) : définitives.
 */
class OrangeCiSmsSender implements SmsSender {

    static final String PROVIDER = "orange-ci";

    private static final Logger LOG = LoggerFactory.getLogger(OrangeCiSmsSender.class);

    private final RestClient client;
    private final OrangeTokenClient tokens;
    private final String senderAddress;
    private final CircuitBreaker circuitBreaker;
    private final RateLimiter rateLimiter;

    OrangeCiSmsSender(
            RestClient client,
            OrangeTokenClient tokens,
            String senderAddress,
            CircuitBreaker circuitBreaker,
            RateLimiter rateLimiter) {
        this.client = client;
        this.tokens = tokens;
        this.senderAddress = senderAddress;
        this.circuitBreaker = circuitBreaker;
        this.rateLimiter = rateLimiter;
    }

    @Override
    public String provider() {
        return PROVIDER;
    }

    @Override
    public SendResult send(SmsMessage message) {
        if (!rateLimiter.acquirePermission()) {
            return SendResult.unavailable("rate-limited");
        }
        try {
            return circuitBreaker.executeSupplier(() -> post(message, true));
        } catch (CallNotPermittedException e) {
            return SendResult.unavailable("circuit-open");
        } catch (ProviderUnavailableException e) {
            LOG.warn("Orange indisponible : {}", e.getMessage());
            return SendResult.transientFailure(e.getMessage());
        }
    }

    private SendResult post(SmsMessage message, boolean mayRefreshToken) {
        try {
            JsonNode response = client.post()
                    .uri("/smsmessaging/v1/outbound/{sender}/requests", "tel:" + senderAddress)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.token())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body(message))
                    .retrieve()
                    .body(JsonNode.class);
            return SendResult.sent(messageId(response));
        } catch (HttpStatusCodeException e) {
            HttpStatusCode status = e.getStatusCode();
            if (status.value() == 401 && mayRefreshToken) {
                tokens.invalidate();
                return post(message, false);
            }
            if (status.is5xxServerError() || status.value() == 401 || status.value() == 403 || status.value() == 429) {
                throw new ProviderUnavailableException("http-" + status.value(), e);
            }
            return SendResult.permanentFailure("http-" + status.value());
        } catch (RestClientException e) {
            // Délai dépassé, connexion refusée, réponse illisible.
            throw new ProviderUnavailableException("io-error", e);
        }
    }

    private Map<String, Object> body(SmsMessage message) {
        return Map.of(
                "outboundSMSMessageRequest",
                Map.of(
                        "address",
                        "tel:" + message.to(),
                        "senderAddress",
                        "tel:" + senderAddress,
                        "senderName",
                        message.senderName(),
                        "outboundSMSTextMessage",
                        Map.of("message", message.text())));
    }

    /** Identifiant du message : dernier segment de {@code resourceURL} dans la réponse. */
    private static String messageId(JsonNode response) {
        if (response == null) {
            return null;
        }
        String url =
                response.path("outboundSMSMessageRequest").path("resourceURL").asString("");
        int slash = url.lastIndexOf('/');
        return url.isEmpty() ? null : url.substring(slash + 1);
    }
}
