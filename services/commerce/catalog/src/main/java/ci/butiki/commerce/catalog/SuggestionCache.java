package ci.butiki.commerce.catalog;

import ci.butiki.commerce.catalog.SearchResponse.Suggestion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Suggestions de saisie gardées peu de temps dans Valkey : la même frappe revient pour tous les visiteurs d'une
 * boutique. La clé commence par la boutique et par un numéro de version propre à elle ; un produit modifié
 * ({@link ProductChanged}, après le commit) incrémente la version, ce qui rend d'un coup toutes les suggestions de
 * cette boutique inaccessibles (elles expirent seules). Valkey en panne : on interroge la base, sans erreur.
 */
@Component
class SuggestionCache {

    private static final Logger LOG = LoggerFactory.getLogger(SuggestionCache.class);
    private static final TypeReference<List<Suggestion>> TYPE = new TypeReference<>() {};

    private final StringRedisTemplate redis;
    private final SearchProperties properties;
    private final JsonMapper json = JsonMapper.builder().build();

    SuggestionCache(StringRedisTemplate redis, SearchProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    Optional<List<Suggestion>> get(UUID shopId, String prefix) {
        try {
            String value = redis.opsForValue().get(key(shopId, prefix));
            return value == null ? Optional.empty() : Optional.of(json.readValue(value, TYPE));
        } catch (RuntimeException e) {
            LOG.warn("Suggestions non lues dans le cache : {}", e.toString());
            return Optional.empty();
        }
    }

    void put(UUID shopId, String prefix, List<Suggestion> suggestions) {
        try {
            redis.opsForValue()
                    .set(key(shopId, prefix), json.writeValueAsString(suggestions), properties.suggestionTtl());
        } catch (RuntimeException e) {
            LOG.warn("Suggestions non gardées dans le cache : {}", e.toString());
        }
    }

    @TransactionalEventListener(fallbackExecution = true)
    void on(ProductChanged event) {
        invalidate(event.shopId());
    }

    void invalidate(UUID shopId) {
        try {
            redis.opsForValue().increment(versionKey(shopId));
        } catch (RuntimeException e) {
            LOG.warn("Suggestions non invalidées, Valkey injoignable (elles expirent seules) : {}", e.toString());
        }
    }

    private String key(UUID shopId, String prefix) {
        String version = redis.opsForValue().get(versionKey(shopId));
        return "commerce:suggest:" + shopId + ":" + (version == null ? "0" : version) + ":" + prefix;
    }

    private static String versionKey(UUID shopId) {
        return "commerce:suggest-version:" + shopId;
    }
}
