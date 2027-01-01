package ci.butiki.commerce.shop;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/**
 * File {@code commerce.account-identity} et sa file morte (docs/evenements.md). Le rejet sans nouvel essai est réglé
 * avec les files des commandes. {@code butiki.shop.consumers.enabled=false} coupe le consommateur.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(name = "butiki.shop.consumers.enabled", matchIfMissing = true)
class PaymentAccountChangedMessaging {

    static final String QUEUE = "commerce.account-identity";
    static final String KEY = "payments.account.changed";
    private static final String DEAD_QUEUE = QUEUE + ".dlq";

    @Bean
    Declarables accountIdentityQueues() {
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

    @Bean
    PaymentAccountChangedConsumer paymentAccountChangedConsumer(JsonMapper json, IdentityVerifications verifications) {
        return new PaymentAccountChangedConsumer(json, verifications);
    }
}
