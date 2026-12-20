package ci.butiki.identity;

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
                        "select count(*) from identity.flyway_schema_history where version = '1' and success",
                        Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "select to_regprocedure('identity.set_updated_at()') is not null", Boolean.class))
                .isTrue();
    }

    @Test
    void twoStepVerificationTablesAreApplied() {
        assertThat(jdbc.queryForObject(
                        "select count(*) from identity.flyway_schema_history where version = '5' and success",
                        Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForList(
                        "select table_name from information_schema.tables where table_schema = 'identity'"
                                + " and table_name in ('totp_credentials', 'recovery_codes', 'security_events')",
                        String.class))
                .containsExactlyInAnyOrder("totp_credentials", "recovery_codes", "security_events");
        assertThat(jdbc.queryForList(
                        "select column_name from information_schema.columns where table_schema = 'identity'"
                                + " and table_name = 'sessions' and column_name in ('amr', 'authenticated_at')",
                        String.class))
                .containsExactlyInAnyOrder("amr", "authenticated_at");
        assertThat(jdbc.queryForObject(
                        "select to_regprocedure('identity.refuse_security_event_change()') is not null", Boolean.class))
                .isTrue();
    }

    @Test
    void consentsTableIsApplied() {
        assertThat(jdbc.queryForObject(
                        "select count(*) from identity.flyway_schema_history where version = '6' and success",
                        Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("select to_regclass('identity.account_consents') is not null", Boolean.class))
                .isTrue();
    }
}
