package ci.butiki.payments;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.messaging.ProcessedEvents;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MigrationsTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ProcessedEvents processed;

    @Test
    void baselineIsApplied() {
        assertThat(jdbc.queryForObject(
                        "select count(*) from payments.flyway_schema_history where version = '1' and success",
                        Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "select to_regprocedure('payments.set_updated_at()') is not null", Boolean.class))
                .isTrue();
    }

    @Test
    void messagingTablesAreCreated() {
        // La base est partagée entre les tests : on vérifie la table, pas son contenu.
        assertThat(jdbc.queryForObject("select to_regclass('payments.outbox_events') is not null", Boolean.class))
                .isTrue();
        var id = java.util.UUID.randomUUID();
        assertThat(processed.markProcessed("test", id)).isTrue();
        assertThat(processed.markProcessed("test", id)).isFalse();
    }
}
