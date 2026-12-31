package ci.butiki.identity.privacy;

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
 * File {@code identity.erasure-results} et sa file morte (docs/evenements.md).
 * {@code butiki.identity.consumers.enabled=false} coupe le consommateur.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(name = "butiki.identity.consumers.enabled", matchIfMissing = true)
class ErasureMessaging {

    static final String QUEUE = AccountDeletions.CONSUMER;
    static final String KEY = "commerce.account.erasure-processed";
    private static final String DEAD_QUEUE = QUEUE + ".dlq";

    @Bean
    Declarables erasureResultQueues() {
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
    ErasureResultConsumer erasureResultConsumer(JsonMapper json, AccountDeletions deletions) {
        return new ErasureResultConsumer(json, deletions);
    }
}
