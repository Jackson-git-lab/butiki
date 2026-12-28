package ci.butiki.payments.payment;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({PaymentProperties.class, SubscriptionProperties.class, PrivacyProperties.class})
class PaymentConfiguration {}
