package ci.butiki.payments.payment;

import ci.butiki.messaging.ProcessedEvents;
import ci.butiki.payments.account.PlatformAccounts;
import java.time.Clock;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * File {@code payments.subscription-awaiting-payment} et sa file morte (docs/evenements.md).
 * {@code butiki.payments.consumers.enabled=false} coupe le consommateur.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(name = "butiki.payments.consumers.enabled", matchIfMissing = true)
class SubscriptionPaymentMessaging {

    static final String QUEUE = "payments.subscription-awaiting-payment";
    static final String KEY = "commerce.subscription.awaiting-payment";
    private static final String DEAD_QUEUE = QUEUE + ".dlq";

    @Bean
    Declarables subscriptionPaymentQueues() {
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

    @Bean
    SubscriptionPaymentConsumer subscriptionPaymentConsumer(
            JsonMapper json,
            ProcessedEvents processed,
            TransactionTemplate transactions,
            PaymentStore store,
            Payments payments,
            PlatformAccounts platform,
            PaymentProperties properties,
            SubscriptionProperties subscription,
            Clock clock) {
        return new SubscriptionPaymentConsumer(
                json, processed, transactions, store, payments, platform, properties, subscription, clock);
    }
}
