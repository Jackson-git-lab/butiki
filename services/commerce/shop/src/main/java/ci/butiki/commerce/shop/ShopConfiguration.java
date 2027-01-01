package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.CacheDefinition;
import ci.butiki.commerce.tenancy.Country;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({ShopProperties.class, ClosureProperties.class})
class ShopConfiguration {

    @Bean
    CacheDefinition shopCache() {
        return new CacheDefinition(ShopReads.CACHE, ShopResponse.class);
    }

    @Bean
    CacheDefinition shopCountryCache() {
        return new CacheDefinition(ShopCountryReads.CACHE, Country.class);
    }

    @Bean
    ShopOwners shopOwners(RestClient.Builder builder, ShopProperties properties) {
        return new IdentityShopOwners(builder, properties);
    }

    @Bean
    IdentityTeam identityTeam(RestClient.Builder builder, ShopProperties properties, ObjectMapper json) {
        return new IdentityTeam(builder, properties, json);
    }
}
