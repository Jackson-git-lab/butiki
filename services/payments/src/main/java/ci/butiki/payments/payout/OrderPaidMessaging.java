package ci.butiki.payments.payout;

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
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * File {@code payments.order-paid} et sa file morte (docs/evenements.md). Le rejet sans nouvel essai est réglé avec
 * les files des paiements. {@code butiki.payments.consumers.enabled=false} coupe le consommateur.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(name = "butiki.payments.consumers.enabled", matchIfMissing = true)
class OrderPaidMessaging {

    static final String QUEUE = "payments.order-paid";
    static final String KEY = "commerce.order.paid";
    private static final String DEAD_QUEUE = QUEUE + ".dlq";

    @Bean
    Declarables orderPaidQueues() {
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
    OrderPaidConsumer orderPaidConsumer(
            JsonMapper json,
            ProcessedEvents processed,
            TransactionTemplate transactions,
            PayoutStore store,
            Payouts payouts) {
        return new OrderPaidConsumer(json, processed, transactions, store, payouts);
    }
}
