package ci.butiki.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MigrationsTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PostgreSQLContainer postgres;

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
    void teamMigrationKeepsExistingOwners() {
        jdbc.execute("create database avant_equipe");
        String url = postgres.getJdbcUrl().replace("/" + postgres.getDatabaseName(), "/avant_equipe");
        var source = new DriverManagerDataSource(url, postgres.getUsername(), postgres.getPassword());
        flyway(source, "7").migrate();
        var old = new JdbcTemplate(source);
        UUID account = UUID.randomUUID();
        old.update("insert into identity.accounts (id, phone) values (?, '+2250701020304')", account);
        old.update(
                "insert into identity.shop_memberships (shop_id, account_id, role) values (?, ?, 'SHOP_OWNER')",
                UUID.randomUUID(),
                account);

        flyway(source, "8").migrate();

        assertThat(old.queryForObject(
                        "select count(*) from identity.shop_memberships where staff_profile is null", Integer.class))
                .isEqualTo(1);
        assertThatThrownBy(() -> old.update("update identity.shop_memberships set staff_profile = 'MANAGER'"))
                .hasMessageContaining("ck_shop_memberships_owner_profile");
        old.update(
                "insert into identity.shop_team_events (shop_id, id, actor_id, type) values (?, ?, ?, 'INVITED')",
                UUID.randomUUID(),
                UUID.randomUUID(),
                account);
        assertThatThrownBy(() -> old.update("delete from identity.shop_team_events"))
                .hasMessageContaining("ajout seul");
    }

    private static Flyway flyway(DataSource source, String target) {
        return Flyway.configure()
                .dataSource(source)
                .schemas("identity")
                .defaultSchema("identity")
                .createSchemas(true)
                .target(target)
                .load();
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
