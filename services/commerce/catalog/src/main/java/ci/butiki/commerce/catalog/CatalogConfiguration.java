package ci.butiki.commerce.catalog;

import ci.butiki.commerce.tenancy.CacheDefinition;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({
    CatalogProperties.class,
    StockProperties.class,
    SearchProperties.class,
    ImportImageProperties.class,
    ReportProperties.class
})
class CatalogConfiguration {

    @Bean
    CacheDefinition productCache() {
        return new CacheDefinition(ProductReads.CACHE, ProductResponse.class);
    }
}
