package ci.butiki.notifications.dispatch;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.notifications.NotificationsProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RetentionJobTest extends DispatchSupport {

    private static final NotificationsProperties.Retention RETENTION =
            new NotificationsProperties.Retention(Duration.ofDays(90), Duration.ofDays(30), Duration.ofDays(90));

    private void insertMessage(UUID id, String status, int daysOld) {
        Instant at = clock.instant().minus(Duration.ofDays(daysOld));
        jdbc.update(
                """
                INSERT INTO notifications.outgoing_messages
                    (shop_id, id, source_event_id, template, locale, channel, recipient_hash, recipient_hint,
                     status, next_attempt_at, expires_at, created_at, updated_at)
                VALUES (?, ?, ?, 'test', 'fr', 'SMS', ?, '***78', ?, ?, ?, ?, ?)
                """,
                shopId,
                id,
                UUID.randomUUID(),
                new byte[] {1},
                status,
                java.sql.Timestamp.from(at),
                java.sql.Timestamp.from(at),
                java.sql.Timestamp.from(at),
                java.sql.Timestamp.from(at));
    }

    @Test
    void purgesOldDataAndKeepsTheRest() {
        UUID oldSent = UUID.randomUUID();
        UUID recentSent = UUID.randomUUID();
        UUID oldPending = UUID.randomUUID();
        insertMessage(oldSent, "SENT", 100);
        insertMessage(recentSent, "SENT", 10);
        insertMessage(oldPending, "PENDING", 100);
        jdbc.update("delete from notifications.processed_events");
        jdbc.update("delete from notifications.order_contacts");
        UUID oldEvent = UUID.randomUUID();
        UUID recentEvent = UUID.randomUUID();
        jdbc.update(
                "insert into notifications.processed_events (consumer, event_id, processed_at) values ('q', ?, ?)",
                oldEvent,
                java.sql.Timestamp.from(clock.instant().minus(Duration.ofDays(40))));
        jdbc.update(
                "insert into notifications.processed_events (consumer, event_id, processed_at) values ('q', ?, ?)",
                recentEvent,
                java.sql.Timestamp.from(clock.instant().minus(Duration.ofDays(5))));
        jdbc.update(
                "insert into notifications.order_contacts (shop_id, order_id, phone, locale, created_at) values (?, ?, '+2250712345678', 'fr', ?)",
                shopId,
                UUID.randomUUID(),
                java.sql.Timestamp.from(clock.instant().minus(Duration.ofDays(100))));
        jdbc.update(
                "insert into notifications.order_contacts (shop_id, order_id, phone, locale, created_at) values (?, ?, '+2250712345678', 'fr', ?)",
                shopId,
                UUID.randomUUID(),
                java.sql.Timestamp.from(clock.instant().minus(Duration.ofDays(10))));
        jdbc.update("delete from notifications.merchant_contacts");
        for (int daysAgo : new int[] {100, 10}) {
            jdbc.update(
                    "insert into notifications.merchant_contacts (shop_id, phone, updated_at) values (?, '+2250700000001', ?)",
                    UUID.randomUUID(),
                    java.sql.Timestamp.from(clock.instant().minus(Duration.ofDays(daysAgo))));
        }

        new RetentionJob(jdbc, store, RETENTION, clock).run();

        assertThat(jdbc.queryForList("select id from notifications.outgoing_messages", UUID.class))
                .containsExactlyInAnyOrder(recentSent, oldPending);
        assertThat(jdbc.queryForList("select event_id from notifications.processed_events", UUID.class))
                .containsExactly(recentEvent);
        assertThat(jdbc.queryForObject("select count(*) from notifications.order_contacts", Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from notifications.merchant_contacts", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void failureDoesNotPropagate() {
        var broken = new RetentionJob(
                new org.springframework.jdbc.core.JdbcTemplate(
                        new org.springframework.jdbc.datasource.DriverManagerDataSource(
                                "jdbc:postgresql://localhost:1/x")),
                store,
                RETENTION,
                clock);

        broken.run();
    }
}
