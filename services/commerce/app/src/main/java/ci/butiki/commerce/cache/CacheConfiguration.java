package ci.butiki.commerce.cache;

import ci.butiki.commerce.tenancy.CacheDefinition;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

/**
 * Cache-aside dans Valkey pour les lectures fréquentes (produits, configuration des boutiques).
 *
 * <p>Chaque module déclare ses caches ({@link CacheDefinition}) ; les valeurs sont en JSON typé, lisibles avec
 * {@code valkey-cli}. Les statistiques sont activées : Micrometer publie {@code cache.gets} par résultat
 * ({@code hit} ou {@code miss}), d'où le taux de hit sur le tableau de bord.
 */
@Configuration(proxyBeanMethods = false)
@EnableCaching
class CacheConfiguration {

    @Bean
    RedisCacheManager cacheManager(
            RedisConnectionFactory connections,
            List<CacheDefinition> definitions,
            @Value("${butiki.cache.ttl:10m}") Duration ttl) {
        var defaults = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .disableCachingNullValues()
                .prefixCacheNameWith("commerce:");
        var builder = RedisCacheManager.builder(connections)
                .cacheDefaults(defaults)
                .enableStatistics()
                // Seuls les caches déclarés existent : une faute de frappe dans un nom échoue au lieu de créer un
                // cache.
                .disableCreateOnMissingCache();
        for (CacheDefinition definition : definitions) {
            builder.withCacheConfiguration(
                    definition.name(),
                    defaults.serializeValuesWith(
                            SerializationPair.fromSerializer(new JacksonJsonRedisSerializer<>(definition.type()))));
        }
        return builder.build();
    }
}
