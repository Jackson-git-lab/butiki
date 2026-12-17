package ci.butiki.commerce.subscriptions;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties(SubscriptionProperties.class)
class SubscriptionsConfiguration {

    @Bean
    PaymentOutages paymentOutages(SubscriptionProperties properties) {
        return new ConfiguredPaymentOutages(properties);
    }

    /** {@code butiki.subscriptions.scheduler.enabled=false} coupe la tâche (tests, service lancé seul). */
    @Bean
    @ConditionalOnBooleanProperty(name = "butiki.subscriptions.scheduler.enabled", matchIfMissing = true)
    SubscriptionScheduler subscriptionScheduler(Subscriptions subscriptions) {
        return new SubscriptionScheduler(subscriptions);
    }
}
