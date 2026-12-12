package ci.butiki.notifications.messaging;

import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Exchanges et files du worker, déclarés par RabbitAdmin à la connexion. Les exchanges reprennent les arguments de
 * leurs propriétaires (commerce déclare {@code butiki.commerce}) : une déclaration différente serait refusée.
 */
@Configuration(proxyBeanMethods = false)
class RabbitTopology {

    static final String COMMERCE_EXCHANGE = "butiki.commerce";
    static final String DEAD_LETTER_EXCHANGE = "butiki.dlx";

    static final String ORDER_CREATED_QUEUE = "notifications.order-created";
    static final String ORDER_CREATED_KEY = "commerce.order.created";

    static final String ORDER_STATUS_QUEUE = "notifications.order-status";
    static final String[] ORDER_STATUS_KEYS = {
        "commerce.order.paid",
        "commerce.order.preparing",
        "commerce.order.shipped",
        "commerce.order.delivered",
        "commerce.order.cancelled"
    };

    @Bean
    TopicExchange commerceExchange() {
        return new TopicExchange(COMMERCE_EXCHANGE, true, false);
    }

    @Bean
    DirectExchange deadLetterExchange() {
        return ExchangeBuilder.directExchange(DEAD_LETTER_EXCHANGE)
                .durable(true)
                .build();
    }

    @Bean
    Declarables orderCreatedQueues(TopicExchange commerceExchange, DirectExchange deadLetterExchange) {
        return ConsumerQueues.declare(ORDER_CREATED_QUEUE, commerceExchange, deadLetterExchange, ORDER_CREATED_KEY);
    }

    @Bean
    Declarables orderStatusQueues(TopicExchange commerceExchange, DirectExchange deadLetterExchange) {
        return ConsumerQueues.declare(ORDER_STATUS_QUEUE, commerceExchange, deadLetterExchange, ORDER_STATUS_KEYS);
    }
}
