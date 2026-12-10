package ci.butiki.commerce;

import java.time.Duration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

/**
 * PostgreSQL, Valkey et RabbitMQ jetables pour les tests, dans la même version que l'environnement de développement.
 *
 * <p>Le conteneur est partagé par toutes les classes de test du module : il ne démarre qu'une fois. L'application
 * s'y connecte avec l'utilisateur {@code commerce}, sans droits de superutilisateur, pour que la Row-Level
 * Security s'applique comme en production.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine")
            .withInitScript("postgres/utilisateur-application.sql")
            .withStartupTimeout(Duration.ofMinutes(3));

    /** Valkey parle le protocole de Redis : Spring s'y connecte comme à un Redis. */
    private static final GenericContainer<?> VALKEY = new GenericContainer<>("valkey/valkey:9-alpine")
            .withExposedPorts(6379)
            .withStartupTimeout(Duration.ofMinutes(3));

    private static final RabbitMQContainer RABBITMQ =
            new RabbitMQContainer("rabbitmq:4.2-alpine").withStartupTimeout(Duration.ofMinutes(3));

    @Bean
    @ServiceConnection
    RabbitMQContainer rabbitmq() {
        return RABBITMQ;
    }

    @Bean
    @ServiceConnection(name = "redis")
    GenericContainer<?> valkey() {
        return VALKEY;
    }

    @Bean
    PostgreSQLContainer postgres() {
        return POSTGRES;
    }

    @Bean
    DynamicPropertyRegistrar applicationUser(PostgreSQLContainer postgres) {
        return registry -> {
            registry.add("spring.datasource.url", postgres::getJdbcUrl);
            registry.add("spring.datasource.username", () -> "commerce");
            registry.add("spring.datasource.password", () -> "commerce");
        };
    }
}
