package ci.butiki.commerce;

import java.util.List;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Applique les migrations de chaque module de Commerce dans son propre schéma, avec son propre historique
 * Flyway ({@code <schema>.flyway_schema_history}).
 *
 * <p>Un module peut ainsi devenir un service à part en emportant ses migrations et son historique, sans
 * toucher aux autres (ADR 0003). Les scripts d'un module sont dans {@code db/migration/<module>}.
 */
@Component
class ModuleMigrations implements InitializingBean {

    private final DataSource dataSource;
    private final List<String> modules;

    ModuleMigrations(DataSource dataSource, @Value("${butiki.migrations.modules}") List<String> modules) {
        this.dataSource = dataSource;
        this.modules = modules;
    }

    @Override
    public void afterPropertiesSet() {
        for (String module : modules) {
            Flyway.configure()
                    .dataSource(dataSource)
                    .schemas(module)
                    .defaultSchema(module)
                    .createSchemas(true)
                    .locations("classpath:db/migration/" + module)
                    .load()
                    .migrate();
        }
    }
}
