package ci.butiki.commerce.subscriptions;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties({SubscriptionProperties.class, InvoiceProperties.class})
class SubscriptionsConfiguration {

    @Bean
    PaymentOutages paymentOutages(SubscriptionProperties properties) {
        return new ConfiguredPaymentOutages(properties);
    }

    @Bean
    InvoiceStorage invoiceStorage(InvoiceProperties properties) {
        return new S3InvoiceStorage(properties);
    }

    @Bean
    InvoiceSettingsCheck invoiceSettingsCheck(InvoiceProperties properties, Environment environment) {
        return new InvoiceSettingsCheck(properties, environment);
    }

    /** {@code butiki.invoices.catch-up.enabled=false} coupe le rattrapage des PDF (tests, service lancé seul). */
    @Bean
    @ConditionalOnBooleanProperty(name = "butiki.invoices.catch-up.enabled", matchIfMissing = true)
    InvoiceCatchUp invoiceCatchUp(Invoices invoices) {
        return new InvoiceCatchUp(invoices);
    }

    /** {@code butiki.subscriptions.scheduler.enabled=false} coupe la tâche (tests, service lancé seul). */
    @Bean
    @ConditionalOnBooleanProperty(name = "butiki.subscriptions.scheduler.enabled", matchIfMissing = true)
    SubscriptionScheduler subscriptionScheduler(Subscriptions subscriptions) {
        return new SubscriptionScheduler(subscriptions);
    }
}
