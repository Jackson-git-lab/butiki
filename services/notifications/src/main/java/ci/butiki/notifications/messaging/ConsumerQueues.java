package ci.butiki.notifications.messaging;

import java.util.ArrayList;
import java.util.List;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;

/**
 * Assemble la file d'un consommateur et sa file morte (docs/evenements.md) : file {@code quorum} avec limite de
 * livraisons, rejet vers {@code butiki.dlx} avec pour clé le nom de la file, file {@code <file>.dlq} liée à cet
 * exchange.
 */
final class ConsumerQueues {

    /** Livraisons d'un même message avant la file morte (reprises après un plantage du consommateur). */
    static final int DELIVERY_LIMIT = 5;

    private ConsumerQueues() {}

    static Declarables declare(String queue, TopicExchange exchange, DirectExchange deadLetters, String... keys) {
        List<Declarable> declarables = new ArrayList<>();
        Queue main = QueueBuilder.durable(queue)
                .quorum()
                .deadLetterExchange(deadLetters.getName())
                .deadLetterRoutingKey(queue)
                .deliveryLimit(DELIVERY_LIMIT)
                .build();
        declarables.add(main);
        for (String key : keys) {
            declarables.add(BindingBuilder.bind(main).to(exchange).with(key));
        }
        Queue dead = QueueBuilder.durable(deadQueue(queue)).quorum().build();
        declarables.add(dead);
        declarables.add(BindingBuilder.bind(dead).to(deadLetters).with(queue));
        return new Declarables(declarables);
    }

    static String deadQueue(String queue) {
        return queue + ".dlq";
    }
}
