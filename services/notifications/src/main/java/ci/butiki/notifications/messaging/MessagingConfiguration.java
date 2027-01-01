package ci.butiki.notifications.messaging;

import ci.butiki.notifications.NotificationsMetrics;
import ci.butiki.notifications.NotificationsProperties;
import ci.butiki.notifications.contact.MerchantContacts;
import ci.butiki.notifications.contact.OrderContacts;
import ci.butiki.notifications.dispatch.OutgoingMessageStore;
import java.time.Clock;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitListenerRetrySettingsCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Consommateurs RabbitMQ ; {@code butiki.notifications.consumers.enabled=false} les coupe. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(name = "butiki.notifications.consumers.enabled", matchIfMissing = true)
class MessagingConfiguration {

    @Bean
    ProcessedEvents processedEvents(JdbcTemplate jdbc) {
        return new ProcessedEvents(jdbc);
    }

    @Bean
    OrderMessages orderMessages(OutgoingMessageStore store, NotificationsProperties properties, Clock clock) {
        return new OrderMessages(store, properties.dispatcher().expireAfter(), clock);
    }

    @Bean
    OrderCreatedConsumer orderCreatedConsumer(
            JsonMapper json,
            PlatformTransactionManager transactionManager,
            ProcessedEvents processedEvents,
            OrderContacts contacts,
            MerchantContacts merchants,
            OrderMessages messages,
            NotificationsProperties properties,
            NotificationsMetrics metrics) {
        return new OrderCreatedConsumer(
                json,
                new TransactionTemplate(transactionManager),
                processedEvents,
                contacts,
                merchants,
                messages,
                properties.links().merchantOrders(),
                properties.reducedSms(),
                metrics);
    }

    @Bean
    OrderStatusConsumer orderStatusConsumer(
            JsonMapper json,
            PlatformTransactionManager transactionManager,
            ProcessedEvents processedEvents,
            OrderContacts contacts,
            OrderMessages messages,
            NotificationsProperties properties,
            NotificationsMetrics metrics) {
        return new OrderStatusConsumer(
                json,
                new TransactionTemplate(transactionManager),
                processedEvents,
                contacts,
                messages,
                properties.reducedSms(),
                metrics);
    }

    @Bean
    CustomerErasedConsumer customerErasedConsumer(
            JsonMapper json,
            PlatformTransactionManager transactionManager,
            ProcessedEvents processedEvents,
            OrderContacts contacts,
            OutgoingMessageStore store,
            NotificationsMetrics metrics) {
        return new CustomerErasedConsumer(
                json, new TransactionTemplate(transactionManager), processedEvents, contacts, store, metrics);
    }

    @Bean
    ShopClosedConsumer shopClosedConsumer(
            JsonMapper json,
            PlatformTransactionManager transactionManager,
            ProcessedEvents processedEvents,
            MerchantContacts merchants,
            NotificationsMetrics metrics) {
        return new ShopClosedConsumer(
                json, new TransactionTemplate(transactionManager), processedEvents, merchants, metrics);
    }

    @Bean
    PurgeAnnouncedConsumer purgeAnnouncedConsumer(
            JsonMapper json,
            PlatformTransactionManager transactionManager,
            ProcessedEvents processedEvents,
            MerchantPaymentMessages messages,
            NotificationsProperties properties,
            NotificationsMetrics metrics) {
        return new PurgeAnnouncedConsumer(
                json,
                new TransactionTemplate(transactionManager),
                processedEvents,
                messages,
                properties.links().merchantSettings(),
                metrics);
    }

    @Bean
    DomainFailingConsumer domainFailingConsumer(
            JsonMapper json,
            PlatformTransactionManager transactionManager,
            ProcessedEvents processedEvents,
            MerchantPaymentMessages messages,
            NotificationsMetrics metrics) {
        return new DomainFailingConsumer(
                json, new TransactionTemplate(transactionManager), processedEvents, messages, metrics);
    }

    @Bean
    MerchantPaymentMessages merchantPaymentMessages(OrderMessages messages, NotificationsProperties properties) {
        return new MerchantPaymentMessages(messages, properties.reducedSms());
    }

    @Bean
    PayoutConsumer payoutConsumer(
            JsonMapper json,
            PlatformTransactionManager transactionManager,
            ProcessedEvents processedEvents,
            MerchantContacts merchants,
            OrderContacts contacts,
            MerchantPaymentMessages messages,
            NotificationsProperties properties,
            NotificationsMetrics metrics) {
        return new PayoutConsumer(
                json,
                new TransactionTemplate(transactionManager),
                processedEvents,
                merchants,
                contacts,
                messages,
                properties.links().merchantPayments(),
                metrics);
    }

    @Bean
    RefundConsumer refundConsumer(
            JsonMapper json,
            PlatformTransactionManager transactionManager,
            ProcessedEvents processedEvents,
            MerchantContacts merchants,
            OrderContacts contacts,
            OrderMessages orderMessages,
            MerchantPaymentMessages messages,
            NotificationsProperties properties,
            NotificationsMetrics metrics) {
        return new RefundConsumer(
                json,
                new TransactionTemplate(transactionManager),
                processedEvents,
                merchants,
                contacts,
                orderMessages,
                messages,
                properties.links().merchantOrders(),
                metrics);
    }

    @Bean
    PaymentReadyConsumer paymentReadyConsumer(
            JsonMapper json,
            PlatformTransactionManager transactionManager,
            ProcessedEvents processedEvents,
            MerchantContacts merchants,
            MerchantPaymentMessages messages,
            NotificationsMetrics metrics) {
        return new PaymentReadyConsumer(
                json, new TransactionTemplate(transactionManager), processedEvents, merchants, messages, metrics);
    }

    @Bean
    InvoiceIssuedConsumer invoiceIssuedConsumer(
            JsonMapper json,
            PlatformTransactionManager transactionManager,
            ProcessedEvents processedEvents,
            MerchantContacts merchants,
            OrderMessages messages,
            NotificationsProperties properties,
            NotificationsMetrics metrics) {
        return new InvoiceIssuedConsumer(
                json,
                new TransactionTemplate(transactionManager),
                processedEvents,
                merchants,
                messages,
                properties.links().merchantOffers(),
                metrics);
    }

    @Bean
    RiskFlaggedConsumer riskFlaggedConsumer(
            JsonMapper json,
            PlatformTransactionManager transactionManager,
            ProcessedEvents processedEvents,
            MerchantContacts merchants,
            OrderMessages messages,
            NotificationsProperties properties,
            NotificationsMetrics metrics) {
        return new RiskFlaggedConsumer(
                json,
                new TransactionTemplate(transactionManager),
                processedEvents,
                merchants,
                messages,
                properties.links().merchantPayments(),
                metrics);
    }

    /** Un rejet demandé par le consommateur (message inutilisable) n'est pas réessayé : file morte tout de suite. */
    @Bean
    RabbitListenerRetrySettingsCustomizer noRetryOnRejection() {
        return settings -> settings.setExceptionPredicate(error -> !isRejection(error));
    }

    static boolean isRejection(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof AmqpRejectAndDontRequeueException) {
                return true;
            }
        }
        return false;
    }
}
