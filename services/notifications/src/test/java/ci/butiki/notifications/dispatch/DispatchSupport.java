package ci.butiki.notifications.dispatch;

import ci.butiki.notifications.Channel;
import ci.butiki.notifications.MutableClock;
import ci.butiki.notifications.NotificationsMetrics;
import ci.butiki.notifications.NotificationsProperties;
import ci.butiki.notifications.RecipientHasher;
import ci.butiki.notifications.SendResult;
import ci.butiki.notifications.TestcontainersConfiguration;
import ci.butiki.notifications.mail.MailMessage;
import ci.butiki.notifications.mail.MailSender;
import ci.butiki.notifications.sms.SmsMessage;
import ci.butiki.notifications.sms.SmsRouter;
import ci.butiki.notifications.sms.SmsSender;
import ci.butiki.notifications.template.TemplateCatalog;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Socle des tests du répartiteur : vrai PostgreSQL, faux expéditeurs, horloge réglable. Le répartiteur et les
 * consommateurs automatiques sont coupés ; chaque test construit le sien.
 */
@SpringBootTest(
        properties = {"butiki.notifications.dispatcher.enabled=false", "butiki.notifications.consumers.enabled=false"})
@Import(TestcontainersConfiguration.class)
abstract class DispatchSupport {

    static final String PHONE = "+2250712345678";

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JsonMapper json;

    @Autowired
    RecipientHasher hasher;

    @Autowired
    TemplateCatalog templates;

    @Autowired
    MeterRegistry meters;

    final MutableClock clock = new MutableClock(Instant.parse("2026-12-12T10:00:00Z"));
    final FakeSms sms = new FakeSms();
    final FakeMail mail = new FakeMail();
    final UUID shopId = UUID.randomUUID();

    OutgoingMessageStore store;
    Dispatcher dispatcher;

    @BeforeEach
    void setUpDispatcher() {
        jdbc.update("delete from notifications.outgoing_messages");
        store = new OutgoingMessageStore(jdbc, json, hasher);
        dispatcher = dispatcher(store, 20, 5);
    }

    Dispatcher dispatcher(OutgoingMessageStore store, int batchSize, int maxAttempts) {
        // Pays de l'indicatif : CI → faux fournisseur ; les autres : pas de SMS.
        var router = new SmsRouter(List.of(sms), Map.of("CI", "fake"), "none", "Butiki");
        var settings = new NotificationsProperties.Dispatcher(
                true, Duration.ofSeconds(2), batchSize, Duration.ofMinutes(2), maxAttempts, Duration.ofHours(24));
        return new Dispatcher(
                store,
                router,
                mail,
                templates,
                new RetryPolicy(() -> 0.5),
                new NotificationsMetrics(meters),
                settings,
                clock);
    }

    UUID enqueue(String phone, String fallbackEmail) {
        return enqueue(phone, fallbackEmail, clock.instant().plus(Duration.ofHours(24)));
    }

    UUID enqueue(String phone, String fallbackEmail, Instant expiresAt) {
        UUID eventId = UUID.randomUUID();
        boolean created = store.enqueue(
                new NewMessage(
                        shopId,
                        eventId,
                        "test",
                        "CUSTOMER",
                        "fr",
                        Channel.SMS,
                        1,
                        phone,
                        fallbackEmail,
                        Map.of("orderNumber", "CMD-" + eventId.toString().substring(0, 8), "shopName", "Chez Awa"),
                        expiresAt),
                clock.instant());
        if (!created) {
            throw new IllegalStateException("message en double");
        }
        return jdbc.queryForObject(
                "select id from notifications.outgoing_messages where source_event_id = ?", UUID.class, eventId);
    }

    Map<String, Object> row(UUID id) {
        return jdbc.queryForMap("select * from notifications.outgoing_messages where id = ?", id);
    }

    /** Faux fournisseur SMS : rend les résultats programmés, puis « envoyé ». */
    static class FakeSms implements SmsSender {

        final Queue<SendResult> results = new ArrayDeque<>();
        final Queue<SmsMessage> sent = new ConcurrentLinkedQueue<>();

        @Override
        public String provider() {
            return "fake";
        }

        @Override
        public SendResult send(SmsMessage message) {
            sent.add(message);
            synchronized (results) {
                SendResult next = results.poll();
                return next == null ? SendResult.sent("sms-" + sent.size()) : next;
            }
        }
    }

    static class FakeMail implements MailSender {

        final Queue<SendResult> results = new ArrayDeque<>();
        final Queue<MailMessage> sent = new ConcurrentLinkedQueue<>();

        @Override
        public String provider() {
            return "fake-mail";
        }

        @Override
        public SendResult send(MailMessage message) {
            sent.add(message);
            SendResult next = results.poll();
            return next == null ? SendResult.sent("mail-" + sent.size()) : next;
        }
    }
}
