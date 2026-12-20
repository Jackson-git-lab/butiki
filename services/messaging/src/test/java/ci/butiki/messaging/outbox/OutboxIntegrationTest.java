package ci.butiki.messaging.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.messaging.ProcessedEvents;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

@SpringBootTest(
        properties = {
            "butiki.outbox.tables=public.outbox_events",
            "butiki.outbox.exchange=butiki.test",
            "butiki.outbox.poll-interval=200ms",
            "spring.rabbitmq.publisher-confirm-type=simple"
        })
@Import(OutboxIntegrationTest.Containers.class)
class OutboxIntegrationTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Application {

        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }

        @Bean
        MeterRegistry meters() {
            return new SimpleMeterRegistry();
        }
    }

    static class Containers {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:16-alpine").withStartupTimeout(Duration.ofMinutes(3));
        }

        @Bean
        @ServiceConnection
        RabbitMQContainer rabbit() {
            return new RabbitMQContainer("rabbitmq:4.2-management-alpine").withStartupTimeout(Duration.ofMinutes(3));
        }
    }

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    RabbitTemplate rabbit;

    @Autowired
    AmqpAdmin admin;

    @Autowired
    TopicExchange exchange;

    @Autowired
    MeterRegistry meters;

    @Test
    void anEventWrittenInTheTableReachesTheExchangeAndIsMarkedPublished() {
        jdbc.execute("""
                create table if not exists public.outbox_events (
                    shop_id uuid not null, id uuid primary key, type text not null, version integer not null,
                    payload jsonb not null, correlation_id text,
                    occurred_at timestamptz not null default now(), published_at timestamptz)""");
        Queue queue = new Queue("relay-test", false, false, true);
        admin.declareExchange(exchange);
        admin.declareQueue(queue);
        Binding binding = BindingBuilder.bind(queue).to(exchange).with("test.#");
        admin.declareBinding(binding);
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into public.outbox_events (shop_id, id, type, version, payload)
                values (?, ?, 'test.thing.happened', 1, '{"n": 1}'::jsonb)""", UUID.randomUUID(), id);

        Message message = rabbit.receive(queue.getName(), 30_000);

        assertThat(message).isNotNull();
        assertThat(message.getMessageProperties().getMessageId()).isEqualTo(id.toString());
        assertThat(new String(message.getBody(), StandardCharsets.UTF_8))
                .contains("\"type\": \"test.thing.happened\"")
                .contains("\"data\": {\"n\": 1}");
        assertThat(published(id)).isTrue();
        assertThat(meters.get("butiki.outbox.pending")
                        .tag("table", "public.outbox_events")
                        .gauge()
                        .value())
                .isZero();
    }

    @Test
    void anEventIsProcessedOncePerConsumer() {
        jdbc.execute("""
                create table if not exists public.processed_events (
                    consumer text not null, event_id uuid not null, primary key (consumer, event_id))""");
        var processed = new ProcessedEvents(jdbc, "public.processed_events");
        UUID id = UUID.randomUUID();

        assertThat(processed.markProcessed("orders", id)).isTrue();
        assertThat(processed.markProcessed("orders", id)).isFalse();
        assertThat(processed.markProcessed("others", id)).isTrue();
        assertThatThrownBy(() -> new ProcessedEvents(jdbc, "a.b; drop table x"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void thePurgeDeletesOldPublishedEventsOnly() {
        jdbc.execute("""
                create table if not exists public.outbox_events (
                    shop_id uuid not null, id uuid primary key, type text not null, version integer not null,
                    payload jsonb not null, correlation_id text,
                    occurred_at timestamptz not null default now(), published_at timestamptz)""");
        UUID oldPublished = UUID.randomUUID();
        UUID recentPublished = UUID.randomUUID();
        UUID oldPending = UUID.randomUUID();
        insert(oldPublished, "now() - interval '8 days'");
        insert(recentPublished, "now() - interval '1 day'");
        insert(oldPending, "null");
        var store = new OutboxStore(jdbc);

        int deleted = store.purgePublished(
                "public.outbox_events", java.time.Instant.now().minus(Duration.ofDays(7)), 10);

        assertThat(deleted).isEqualTo(1);
        assertThat(exists(oldPublished)).isFalse();
        assertThat(exists(recentPublished)).isTrue();
        assertThat(exists(oldPending)).isTrue();
        // Nettoyage : le relais publie l'événement resté en attente, sans qu'il gêne les autres tests.
        jdbc.update("delete from public.outbox_events where type = 'purge.checked'");
    }

    private void insert(UUID id, String publishedAt) {
        jdbc.update("""
                insert into public.outbox_events (shop_id, id, type, version, payload, occurred_at, published_at)
                values (?, ?, 'purge.checked', 1, '{}'::jsonb, now() - interval '9 days', %s)""".formatted(publishedAt), UUID.randomUUID(), id);
    }

    private boolean exists(UUID id) {
        return Boolean.TRUE.equals(
                jdbc.queryForObject("select count(*) > 0 from public.outbox_events where id = ?", Boolean.class, id));
    }

    private boolean published(UUID id) {
        // Le marquage suit la confirmation de RabbitMQ : le message peut arriver juste avant la validation.
        for (int attempt = 0; attempt < 50; attempt++) {
            if (Boolean.TRUE.equals(jdbc.queryForObject(
                    "select published_at is not null from public.outbox_events where id = ?", Boolean.class, id))) {
                return true;
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }
}
