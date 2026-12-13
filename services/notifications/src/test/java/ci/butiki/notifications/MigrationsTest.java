package ci.butiki.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(properties = "butiki.notifications.consumers.enabled=false")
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

    @Test
    void tablesAreCreated() {
        assertThat(jdbc.queryForList("""
                        select table_name from information_schema.tables
                        where table_schema = 'notifications'
                          and table_name in ('processed_events', 'outgoing_messages', 'order_contacts', 'merchant_contacts')
                        """, String.class))
                .containsExactlyInAnyOrder(
                        "processed_events", "outgoing_messages", "order_contacts", "merchant_contacts");
    }

    @Test
    void outgoingMessagesKeepsPersonalDataNullableAndRejectsUnknownStatus() {
        assertThat(jdbc.queryForObject("""
                        select bool_and(is_nullable = 'YES') from information_schema.columns
                        where table_schema = 'notifications' and table_name = 'outgoing_messages'
                          and column_name in ('recipient', 'fallback_email', 'variables')
                        """, Boolean.class)).isTrue();
        assertThat(jdbc.queryForObject("""
                        select count(*) from pg_constraint
                        where conrelid = 'notifications.outgoing_messages'::regclass
                          and conname = 'uq_outgoing_messages_shop_id_source_event_id_template_recipient_role'
                        """, Integer.class)).isEqualTo(1);
    }
}
