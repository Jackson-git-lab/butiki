package ci.butiki.commerce.outbox;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Relais outbox → RabbitMQ ; {@code butiki.outbox.enabled=false} le coupe (service lancé sans RabbitMQ). */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties(OutboxProperties.class)
@ConditionalOnBooleanProperty(name = "butiki.outbox.enabled", matchIfMissing = true)
class OutboxConfiguration {

    /** Exchange durable, déclaré par RabbitAdmin à la première connexion. */
    @Bean
    TopicExchange commerceExchange(OutboxProperties properties) {
        return new TopicExchange(properties.exchange(), true, false);
    }

    @Bean
    OutboxStore outboxStore(JdbcTemplate jdbc, OutboxProperties properties, MeterRegistry meters) {
        OutboxStore store = new OutboxStore(jdbc);
        // Événements en retard : alerte si le nombre grandit (RabbitMQ en panne, relais arrêté).
        for (String table : properties.tables()) {
            Gauge.builder("butiki.outbox.pending", store, s -> s.countPending(table))
                    .tag("table", table)
                    .description("Événements écrits mais pas encore publiés")
                    .register(meters);
        }
        return store;
    }

    @Bean
    OutboxRelay outboxRelay(
            OutboxStore store,
            RabbitTemplate rabbit,
            PlatformTransactionManager transactionManager,
            OutboxProperties properties,
            Clock clock) {
        return new OutboxRelay(
                store,
                new RabbitEventPublisher(rabbit, properties.exchange(), properties.confirmTimeout()),
                new TransactionTemplate(transactionManager),
                properties,
                clock);
    }
}
