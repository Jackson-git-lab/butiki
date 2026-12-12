package ci.butiki.payments.jeko;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Réglages de Jèko ({@code butiki.payments.jeko.*}).
 *
 * @param baseUrl adresse de l'API ; une autre que la vraie n'est acceptée qu'avec {@code simulator}
 * @param simulator développement et CI : l'adresse désigne un faux Jèko
 * @param apiKeyId identifiant de la clé société ; vide tant que Jèko n'a pas ouvert le compte
 * @param apiKey clé société
 * @param platformKeyName nom donné aux clés créées chez les marchands
 * @param redirectHosts domaines vers lesquels un navigateur peut être envoyé, sous-domaines compris
 * @param maxAttempts essais d'un appel qui peut être répété sans risque
 * @param retryWait attente avant le deuxième essai, puis multipliée par le rang de l'essai
 * @param maxRetryAfter au-delà, un {@code Retry-After} n'est pas attendu dans la requête
 * @param rateLimitBlock arrêt de tous les appels après un 429 : Jèko bloque 10 à 15 minutes
 * @param requestsPerMinute limite de Jèko sur une minute, pour toute l'entreprise
 * @param requestsPerFiveMinutes limite de Jèko sur cinq minutes
 * @param instances nombre d'instances de Paiements qui se partagent ces limites
 * @param rateLimitWait attente maximale d'une place avant d'abandonner
 */
@ConfigurationProperties("butiki.payments.jeko")
record JekoProperties(
        @DefaultValue("https://api.jeko.africa") URI baseUrl,
        @DefaultValue("false") boolean simulator,
        @DefaultValue("") String apiKeyId,
        @DefaultValue("") String apiKey,
        @DefaultValue("Butiki") String platformKeyName,
        @DefaultValue({"jeko.africa", "wave.com"}) List<String> redirectHosts,
        @DefaultValue("2s") Duration connectTimeout,
        @DefaultValue("5s") Duration readTimeout,
        @DefaultValue("3") int maxAttempts,
        @DefaultValue("200ms") Duration retryWait,
        @DefaultValue("2s") Duration maxRetryAfter,
        @DefaultValue("15m") Duration rateLimitBlock,
        @DefaultValue("500") int requestsPerMinute,
        @DefaultValue("1000") int requestsPerFiveMinutes,
        @DefaultValue("1") int instances,
        @DefaultValue("1s") Duration rateLimitWait) {

    @Override
    public String toString() {
        return "JekoProperties[baseUrl=" + baseUrl + ", simulator=" + simulator + "]";
    }
}
