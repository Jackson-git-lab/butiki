package ci.butiki.payments.account;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties({AccountProperties.class, PayoutNumberProperties.class, PlatformProperties.class})
class AccountConfiguration {

    @Bean
    ShopLookup shopLookup(AccountProperties properties) {
        return new CommerceShopLookup(properties.commerceUrl());
    }

    @Bean
    SubjectLookup subjectLookup(PayoutNumberProperties properties) {
        return new HttpSubjectLookup(properties.identityUrl(), properties.internalToken());
    }

    @Bean
    IdentityOtp identityOtp(PayoutNumberProperties properties) {
        return new HttpIdentityOtp(properties.identityUrl(), properties.internalToken());
    }
}
