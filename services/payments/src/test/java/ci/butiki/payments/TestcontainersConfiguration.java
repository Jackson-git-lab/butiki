package ci.butiki.payments;

import java.time.Duration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

/**
 * PostgreSQL, Valkey et RabbitMQ jetables pour les tests, dans les versions de l'environnement de développement.
 *
 * <p>Les conteneurs sont partagés par toutes les classes de test du module : ils ne démarrent qu'une fois.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    private static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:16-alpine").withStartupTimeout(Duration.ofMinutes(3));

    private static final RabbitMQContainer RABBIT =
            new RabbitMQContainer("rabbitmq:4.2-management-alpine").withStartupTimeout(Duration.ofMinutes(3));

    /** Valkey parle le protocole de Redis : Spring s'y connecte comme à un Redis. */
    private static final GenericContainer<?> VALKEY = new GenericContainer<>("valkey/valkey:9-alpine")
            .withExposedPorts(6379)
            .withStartupTimeout(Duration.ofMinutes(3));

    @Bean
    @ServiceConnection(name = "redis")
    GenericContainer<?> valkey() {
        return VALKEY;
    }

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return POSTGRES;
    }

    @Bean
    @ServiceConnection
    RabbitMQContainer rabbit() {
        return RABBIT;
    }
}
