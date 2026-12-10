package ci.butiki.commerce.tenancy;

import ci.butiki.security.ShopAccess;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
class TenancyConfiguration implements WebMvcConfigurer {

    private final ShopAccess shopAccess;

    TenancyConfiguration(ShopAccess shopAccess) {
        this.shopAccess = shopAccess;
    }

    /** Remplace le gestionnaire de transactions JPA de Spring Boot (même nom, qui le fait s'effacer). */
    /** Horloge commune aux modules de Commerce ; les tests la remplacent par une horloge fixe. */
    @Bean
    java.time.Clock clock() {
        return java.time.Clock.systemUTC();
    }

    @Bean
    ShopTransactionManager transactionManager(EntityManagerFactory entityManagerFactory) {
        return new ShopTransactionManager(entityManagerFactory);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new ShopRequestInterceptor(shopAccess)).addPathPatterns("/shops/*", "/shops/*/**");
    }
}
