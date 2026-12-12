package ci.butiki.payments.payment;

import ci.butiki.messaging.ProcessedEvents;
import ci.butiki.payments.account.MerchantKeys;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitListenerRetrySettingsCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * File {@code payments.order-awaiting-payment} et sa file morte (docs/evenements.md). L'exchange reprend les arguments
 * de Commerce, son propriétaire. {@code butiki.payments.consumers.enabled=false} coupe le consommateur.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(name = "butiki.payments.consumers.enabled", matchIfMissing = true)
class OrderPaymentMessaging {

    static final String QUEUE = "payments.order-awaiting-payment";
    static final String KEY = "commerce.order.awaiting-payment";
    private static final String DEAD_QUEUE = QUEUE + ".dlq";

    @Bean
    Declarables orderPaymentQueues() {
        var events = new TopicExchange("butiki.commerce", true, false);
        var deadLetters = new DirectExchange("butiki.dlx", true, false);
        Queue queue = QueueBuilder.durable(QUEUE)
                .quorum()
                .deadLetterExchange(deadLetters.getName())
                .deadLetterRoutingKey(QUEUE)
                .deliveryLimit(5)
                .build();
        Queue dead = QueueBuilder.durable(DEAD_QUEUE).quorum().build();
        return new Declarables(
                events,
                deadLetters,
                queue,
                dead,
                BindingBuilder.bind(queue).to(events).with(KEY),
                BindingBuilder.bind(dead).to(deadLetters).with(QUEUE));
    }

    /** Un message inutilisable n'est pas réessayé : file morte tout de suite. */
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

    @Bean
    OrderPaymentConsumer orderPaymentConsumer(
            JsonMapper json,
            ProcessedEvents processed,
            TransactionTemplate transactions,
            PaymentStore store,
            Payments payments,
            MerchantKeys merchants,
            PaymentProperties properties) {
        return new OrderPaymentConsumer(json, processed, transactions, store, payments, merchants, properties);
    }
}
