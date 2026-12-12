package ci.butiki.notifications.messaging;

import ci.butiki.notifications.NotificationsMetrics;
import ci.butiki.notifications.contact.OrderContacts;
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
    OrderCreatedConsumer orderCreatedConsumer(
            JsonMapper json,
            PlatformTransactionManager transactionManager,
            ProcessedEvents processedEvents,
            OrderContacts contacts,
            NotificationsMetrics metrics) {
        return new OrderCreatedConsumer(
                json, new TransactionTemplate(transactionManager), processedEvents, contacts, metrics);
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
