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
        assertThat(jdbc.queryForObject("select count(*) from payments.outbox_events", Integer.class))
                .isZero();
        var id = java.util.UUID.randomUUID();
        assertThat(processed.markProcessed("test", id)).isTrue();
        assertThat(processed.markProcessed("test", id)).isFalse();
    }
}
