package ci.butiki.notifications.dispatch;

import ci.butiki.notifications.NotificationsMetrics;
import ci.butiki.notifications.NotificationsProperties;
import ci.butiki.notifications.RecipientHasher;
import ci.butiki.notifications.mail.MailSender;
import ci.butiki.notifications.sms.SmsRouter;
import ci.butiki.notifications.template.TemplateCatalog;
import java.time.Clock;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class DispatchConfiguration {

    @Bean
    OutgoingMessageStore outgoingMessageStore(JdbcTemplate jdbc, JsonMapper json, RecipientHasher hasher) {
        return new OutgoingMessageStore(jdbc, json, hasher);
    }

    @Bean
    @ConditionalOnBooleanProperty(name = "butiki.notifications.dispatcher.enabled", matchIfMissing = true)
    Dispatcher dispatcher(
            OutgoingMessageStore store,
            SmsRouter router,
            MailSender mailSender,
            TemplateCatalog templates,
            NotificationsMetrics metrics,
            NotificationsProperties properties,
            Clock clock) {
        return new Dispatcher(
                store,
                router,
                mailSender,
                templates,
                new RetryPolicy(() -> ThreadLocalRandom.current().nextDouble()),
                metrics,
                properties.dispatcher(),
                clock);
    }

    @Bean
    RetentionJob retentionJob(
            JdbcTemplate jdbc, OutgoingMessageStore store, NotificationsProperties properties, Clock clock) {
        return new RetentionJob(jdbc, store, properties.retention(), clock);
    }
}
