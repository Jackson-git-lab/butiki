package ci.butiki.commerce;

import java.time.Duration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostgreSQL jetable pour les tests, dans la même version que l'environnement de développement.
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
