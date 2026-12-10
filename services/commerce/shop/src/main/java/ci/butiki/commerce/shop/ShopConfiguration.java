package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.CacheDefinition;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ShopProperties.class)
class ShopConfiguration {

    @Bean
    CacheDefinition shopCache() {
        return new CacheDefinition(ShopReads.CACHE, ShopResponse.class);
    }

    @Bean
    ShopOwners shopOwners(RestClient.Builder builder, ShopProperties properties) {
        return new IdentityShopOwners(builder, properties);
    }
}
