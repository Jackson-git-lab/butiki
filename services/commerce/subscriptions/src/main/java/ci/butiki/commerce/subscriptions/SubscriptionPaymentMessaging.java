package ci.butiki.commerce.subscriptions;

import ci.butiki.messaging.ProcessedEvents;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * File {@code commerce.subscription-payments} et sa file morte (docs/evenements.md).
 * {@code butiki.subscriptions.consumers.enabled=false} coupe le consommateur.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(name = "butiki.subscriptions.consumers.enabled", matchIfMissing = true)
class SubscriptionPaymentMessaging {

    static final String QUEUE = "commerce.subscription-payments";
    static final String CONFIRMED = "payments.payment.confirmed";
    static final String FAILED = "payments.payment.failed";
    private static final String DEAD_QUEUE = QUEUE + ".dlq";

    @Bean
    Declarables subscriptionPaymentQueues() {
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
                BindingBuilder.bind(queue).to(events).with(CONFIRMED),
                BindingBuilder.bind(queue).to(events).with(FAILED),
                BindingBuilder.bind(dead).to(deadLetters).with(QUEUE));
    }

    @Bean
    SubscriptionPaymentConsumer subscriptionPaymentConsumer(
            JsonMapper json,
            JdbcTemplate jdbc,
            PlatformTransactionManager transactionManager,
            SubscriptionPayments payments) {
        return new SubscriptionPaymentConsumer(
                json,
                new ProcessedEvents(jdbc, "subscriptions.processed_events"),
                new TransactionTemplate(transactionManager),
                payments);
    }
}
