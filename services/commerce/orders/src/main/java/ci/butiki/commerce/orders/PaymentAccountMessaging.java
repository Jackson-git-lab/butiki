package ci.butiki.commerce.orders;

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
import tools.jackson.databind.json.JsonMapper;

/**
 * File {@code commerce.account-status} et sa file morte (docs/evenements.md). L'exchange reprend les arguments de
 * Paiements, son propriétaire. {@code butiki.orders.consumers.enabled=false} coupe le consommateur.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(name = "butiki.orders.consumers.enabled", matchIfMissing = true)
class PaymentAccountMessaging {

    static final String QUEUE = "commerce.account-status";
    static final String KEY = "payments.account.changed";
    private static final String DEAD_QUEUE = QUEUE + ".dlq";

    @Bean
    Declarables paymentAccountQueues() {
        var events = new TopicExchange("butiki.payments", true, false);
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
    PaymentAccountConsumer paymentAccountConsumer(JsonMapper json, OnlinePaymentStatuses statuses) {
        return new PaymentAccountConsumer(json, statuses);
    }
}
