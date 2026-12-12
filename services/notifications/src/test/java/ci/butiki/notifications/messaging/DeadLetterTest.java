package ci.butiki.notifications.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.dao.TransientDataAccessResourceException;

class DeadLetterTest extends RabbitTestSupport {

    private final UUID shopId = UUID.randomUUID();

    private Message deadLetter() {
        return rabbit.receive(DEAD_QUEUE, 15_000);
    }

    @Test
    void invalidJsonGoesStraightToTheDeadLetterQueue() {
        double rejected = count("rejected");

        publishToQueue("ceci n'est pas du JSON");

        Message dead = deadLetter();
        assertThat(dead).isNotNull();
        assertThat(new String(dead.getBody())).isEqualTo("ceci n'est pas du JSON");
        // Un seul passage : un message inutilisable n'est pas réessayé.
        assertThat(count("rejected")).isEqualTo(rejected + 1);
        verify(contacts, never()).save(any(), any(), any(), any());
    }

    @Test
    void nonConformingEnvelopeGoesStraightToTheDeadLetterQueue() {
        double rejected = count("rejected");

        publishToQueue("{\"id\":\"pas-un-uuid\",\"type\":\"commerce.order.created\",\"version\":1,\"data\":{}}");

        assertThat(deadLetter()).isNotNull();
        assertThat(count("rejected")).isEqualTo(rejected + 1);
    }

    @Test
    void unknownVersionGoesToTheDeadLetterQueue() {
        double rejected = count("rejected");
        String body = envelope(UUID.randomUUID(), "commerce.order.created", 2, shopId)
                .formatted("{\"orderId\":\"%s\"}".formatted(UUID.randomUUID()));

        publishToQueue(body);

        assertThat(deadLetter()).isNotNull();
        assertThat(count("rejected")).isEqualTo(rejected + 1);
    }

    @Test
    void missingPhoneGoesToTheDeadLetterQueue() {
        String body = envelope(UUID.randomUUID(), "commerce.order.created", 1, shopId)
                .formatted("{\"orderId\":\"%s\",\"customer\":{}}".formatted(UUID.randomUUID()));

        publishToQueue(body);

        assertThat(deadLetter()).isNotNull();
    }

    @Test
    void repeatedTransientErrorIsTriedThreeTimesThenDeadLettered() {
        doThrow(new TransientDataAccessResourceException("base indisponible"))
                .when(contacts)
                .save(any(), any(), any(), any());
        UUID eventId = UUID.randomUUID();

        publish(orderCreated(eventId, shopId, UUID.randomUUID(), "+2250712345678"));

        Message dead = deadLetter();
        assertThat(dead).isNotNull();
        assertThat(dead.getMessageProperties().getHeaders()).containsKey("x-death");
        verify(contacts, times(3)).save(any(), any(), any(), any());
        // Chaque essai a été annulé avec sa marque de dédoublonnage : un rejeu repartira de zéro.
        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> assertThat(jdbc.queryForObject(
                                "select count(*) from notifications.processed_events where event_id = ?",
                                Integer.class,
                                eventId))
                        .isZero());
    }
}
