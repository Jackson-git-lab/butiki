package ci.butiki.notifications;

import static org.assertj.core.api.Assertions.assertThat;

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

    @Test
    void baselineIsApplied() {
        assertThat(jdbc.queryForObject(
                        "select count(*) from notifications.flyway_schema_history where version = '1' and success",
                        Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "select to_regprocedure('notifications.set_updated_at()') is not null", Boolean.class))
                .isTrue();
    }
}
