package ci.butiki.gateway;

import java.time.Duration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;

/**
 * Valkey jetable pour les tests, dans la même version que l'environnement de développement.
 *
 * <p>Valkey parle le protocole de Redis : Spring s'y connecte comme à un Redis.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    private static final GenericContainer<?> VALKEY = new GenericContainer<>("valkey/valkey:9-alpine")
            .withExposedPorts(6379)
            .withStartupTimeout(Duration.ofMinutes(3));

    @Bean
    @ServiceConnection(name = "redis")
    GenericContainer<?> valkey() {
        return VALKEY;
    }
}
