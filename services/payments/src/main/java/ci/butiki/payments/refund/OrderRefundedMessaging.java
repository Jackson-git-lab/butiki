package ci.butiki.payments.refund;

import ci.butiki.messaging.ProcessedEvents;
import java.util.ArrayList;
import java.util.List;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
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
 * Files {@code payments.order-refunded} et {@code payments.order-payment-declined}, avec leurs files mortes
 * (docs/evenements.md). Le rejet sans nouvel essai est réglé avec les files des paiements.
 * {@code butiki.payments.consumers.enabled=false} coupe les consommateurs.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(name = "butiki.payments.consumers.enabled", matchIfMissing = true)
class OrderRefundedMessaging {

    static final String REFUNDED_QUEUE = "payments.order-refunded";
    static final String REFUNDED_KEY = "commerce.order.refunded";
    static final String DECLINED_QUEUE = "payments.order-payment-declined";
    static final String DECLINED_KEY = "commerce.order.payment-declined";

    @Bean
    Declarables orderRefundedQueues() {
        var events = new TopicExchange("butiki.commerce", true, false);
        var deadLetters = new DirectExchange("butiki.dlx", true, false);
        var declarables = new ArrayList<Declarable>();
        declarables.add(events);
        declarables.add(deadLetters);
        declare(declarables, events, deadLetters, REFUNDED_QUEUE, REFUNDED_KEY);
        declare(declarables, events, deadLetters, DECLINED_QUEUE, DECLINED_KEY);
        return new Declarables(declarables);
    }

    private static void declare(
            List<Declarable> into, TopicExchange events, DirectExchange deadLetters, String name, String key) {
        Queue queue = QueueBuilder.durable(name)
                .quorum()
                .deadLetterExchange(deadLetters.getName())
                .deadLetterRoutingKey(name)
                .deliveryLimit(5)
                .build();
        Queue dead = QueueBuilder.durable(name + ".dlq").quorum().build();
        into.add(queue);
        into.add(dead);
        into.add(BindingBuilder.bind(queue).to(events).with(key));
        into.add(BindingBuilder.bind(dead).to(deadLetters).with(name));
    }

    @Bean
    OrderRefundedConsumer orderRefundedConsumer(
            JsonMapper json,
            ProcessedEvents processed,
            TransactionTemplate transactions,
            RefundStore store,
            Refunds refunds) {
        return new OrderRefundedConsumer(json, processed, transactions, store, refunds);
    }

    @Bean
    PaymentDeclinedConsumer paymentDeclinedConsumer(
            JsonMapper json,
            ProcessedEvents processed,
            TransactionTemplate transactions,
            RefundStore store,
            Refunds refunds) {
        return new PaymentDeclinedConsumer(json, processed, transactions, store, refunds);
    }
}
