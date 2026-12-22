package ci.butiki.payments.risk;

import ci.butiki.messaging.ProcessedEvents;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.rabbitmq.autoconfigure.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * File {@code payments.risk} et sa file morte (docs/evenements.md), liée aux événements de commande et de paiement.
 * Un seul consommateur, prefetch 10 : le moteur ne doit jamais ralentir le reste. {@code butiki.risk.enabled=false} ou
 * {@code butiki.payments.consumers.enabled=false} coupent le consommateur.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(
        name = {"butiki.risk.enabled", "butiki.payments.consumers.enabled"},
        matchIfMissing = true)
class RiskMessaging {

    static final String QUEUE = "payments.risk";
    static final String DEAD_LETTER_QUEUE = QUEUE + ".dlq";
    static final String FACTORY = "riskListenerContainerFactory";

    static final Map<String, RiskEvent.Kind> KEYS = Map.of(
            "commerce.order.created", RiskEvent.Kind.ORDER_CREATED,
            "commerce.order.cancelled", RiskEvent.Kind.ORDER_CANCELLED,
            "commerce.order.refunded", RiskEvent.Kind.ORDER_REFUNDED,
            "payments.payment.failed", RiskEvent.Kind.PAYMENT_FAILED,
            "payments.payment.confirmed", RiskEvent.Kind.PAYMENT_CONFIRMED);

    static RiskEvent.Kind kindOf(String type) {
        return KEYS.get(type);
    }

    @Bean
    Declarables riskQueues() {
        var commerce = new TopicExchange("butiki.commerce", true, false);
        var payments = new TopicExchange("butiki.payments", true, false);
        var deadLetters = new DirectExchange("butiki.dlx", true, false);
        Queue queue = QueueBuilder.durable(QUEUE)
                .quorum()
                .deadLetterExchange(deadLetters.getName())
                .deadLetterRoutingKey(QUEUE)
                .deliveryLimit(5)
                .build();
        Queue dead = QueueBuilder.durable(DEAD_LETTER_QUEUE).quorum().build();
        List<Declarable> declarables = new ArrayList<>(List.of(commerce, payments, deadLetters, queue, dead));
        KEYS.keySet()
                .forEach(key -> declarables.add(BindingBuilder.bind(queue)
                        .to(key.startsWith("commerce.") ? commerce : payments)
                        .with(key)));
        declarables.add(BindingBuilder.bind(dead).to(deadLetters).with(QUEUE));
        return new Declarables(declarables);
    }

    @Bean(FACTORY)
    SimpleRabbitListenerContainerFactory riskListenerContainerFactory(
            SimpleRabbitListenerContainerFactoryConfigurer configurer, ConnectionFactory connectionFactory) {
        var factory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(factory, connectionFactory);
        factory.setPrefetchCount(10);
        factory.setConcurrentConsumers(1);
        factory.setMaxConcurrentConsumers(1);
        return factory;
    }

    @Bean
    RiskConsumer riskConsumer(
            JsonMapper json,
            ProcessedEvents processed,
            TransactionTemplate transactions,
            RiskEngine engine,
            RiskHashes hashes) {
        return new RiskConsumer(json, processed, transactions, engine, hashes);
    }
}
