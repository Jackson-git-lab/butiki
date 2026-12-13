package ci.butiki.notifications.dispatch;

import ci.butiki.notifications.NotificationsProperties;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Purge quotidienne : messages à l'état final (90 jours), marques de dédoublonnage (30 jours : un événement rejoué
 * après ce délai serait traité de nouveau) et contacts des commandes et des commerçants (90 jours).
 */
public class RetentionJob {

    private static final Logger LOG = LoggerFactory.getLogger(RetentionJob.class);

    private final JdbcTemplate jdbc;
    private final OutgoingMessageStore messages;
    private final NotificationsProperties.Retention retention;
    private final Clock clock;

    public RetentionJob(
            JdbcTemplate jdbc,
            OutgoingMessageStore messages,
            NotificationsProperties.Retention retention,
            Clock clock) {
        this.jdbc = jdbc;
        this.messages = messages;
        this.retention = retention;
        this.clock = clock;
    }

    @Scheduled(cron = "${butiki.notifications.retention.cron:0 30 3 * * *}")
    public void run() {
        try {
            var now = clock.instant();
            int deletedMessages = messages.deleteFinishedBefore(now.minus(retention.messages()));
            int deletedEvents = jdbc.update(
                    "DELETE FROM notifications.processed_events WHERE processed_at < ?",
                    java.sql.Timestamp.from(now.minus(retention.processedEvents())));
            int deletedContacts = jdbc.update(
                    "DELETE FROM notifications.order_contacts WHERE created_at < ?",
                    java.sql.Timestamp.from(now.minus(retention.contacts())));
            deletedContacts += jdbc.update(
                    "DELETE FROM notifications.merchant_contacts WHERE updated_at < ?",
                    java.sql.Timestamp.from(now.minus(retention.contacts())));
            LOG.info(
                    "Purge : {} messages, {} marques de dédoublonnage, {} contacts",
                    deletedMessages,
                    deletedEvents,
                    deletedContacts);
        } catch (RuntimeException e) {
            LOG.warn("Purge impossible, reprise demain : {}", e.toString());
        }
    }
}
