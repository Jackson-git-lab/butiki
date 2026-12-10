package ci.butiki.commerce.outbox;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

/**
 * Publie sur l'exchange {@code butiki.commerce}, clé de routage = type de l'événement (docs/evenements.md).
 *
 * <p>Confirmations de publication : RabbitMQ accuse réception de chaque message une fois écrit. Tant qu'il ne
 * l'a pas fait, l'événement n'est pas marqué publié et repartira au prochain passage.
 */
class RabbitEventPublisher implements EventPublisher {

    private final RabbitTemplate rabbit;
    private final String exchange;
    private final Duration confirmTimeout;

    RabbitEventPublisher(RabbitTemplate rabbit, String exchange, Duration confirmTimeout) {
        this.rabbit = rabbit;
        this.exchange = exchange;
        this.confirmTimeout = confirmTimeout;
    }

    @Override
    public void publish(List<PendingEvent> events) {
        rabbit.invoke(channel -> {
            for (PendingEvent event : events) {
                channel.send(exchange, event.type(), message(event));
            }
            channel.waitForConfirmsOrDie(confirmTimeout.toMillis());
            return null;
        });
    }

    private static Message message(PendingEvent event) {
        return MessageBuilder.withBody(event.envelope().getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setContentEncoding(StandardCharsets.UTF_8.name())
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .setMessageId(event.id().toString())
                .setType(event.type())
                .setCorrelationId(
                        event.correlationId() != null
                                ? event.correlationId()
                                : event.id().toString())
                .build();
    }
}
