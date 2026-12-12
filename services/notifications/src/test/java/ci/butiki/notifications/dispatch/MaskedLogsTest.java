package ci.butiki.notifications.dispatch;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.notifications.Channel;
import ci.butiki.notifications.NotificationsMetrics;
import ci.butiki.notifications.NotificationsProperties;
import ci.butiki.notifications.mail.MailSender;
import ci.butiki.notifications.sms.SmsRouter;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** Avec les expéditeurs « journal » de la configuration, ni numéro ni adresse ne sortent en clair dans les journaux. */
@ExtendWith(OutputCaptureExtension.class)
class MaskedLogsTest extends DispatchSupport {

    @Autowired
    SmsRouter realRouter;

    @Autowired
    MailSender realMail;

    @Test
    void phoneNumbersAndAddressesNeverAppearInClear(CapturedOutput output) {
        var settings = new NotificationsProperties.Dispatcher(
                true, Duration.ofSeconds(2), 20, Duration.ofMinutes(2), 5, Duration.ofHours(24));
        var real = new Dispatcher(
                store,
                realRouter,
                realMail,
                templates,
                new RetryPolicy(() -> 0.5),
                new NotificationsMetrics(meters),
                settings,
                clock);
        UUID eventId = UUID.randomUUID();
        store.enqueue(
                new NewMessage(
                        shopId,
                        eventId,
                        "test",
                        "CUSTOMER",
                        "fr",
                        Channel.SMS,
                        1,
                        "+2250712345678",
                        "client.secret@example.com",
                        Map.of("orderNumber", "CMD-1", "shopName", "Chez Awa"),
                        clock.instant().plusSeconds(3600)),
                clock.instant());
        UUID mailEvent = UUID.randomUUID();
        store.enqueue(
                new NewMessage(
                        shopId,
                        mailEvent,
                        "test",
                        "MERCHANT",
                        "fr",
                        Channel.EMAIL,
                        1,
                        "marchand.secret@example.com",
                        null,
                        Map.of("orderNumber", "CMD-2", "shopName", "Chez Awa"),
                        clock.instant().plusSeconds(3600)),
                clock.instant());

        real.run();

        assertThat(output.getAll())
                .contains("***78")
                .contains("Butiki : commande CMD-1")
                .doesNotContain("2250712345678")
                .doesNotContain("0712345678")
                .doesNotContain("client.secret@example.com")
                .doesNotContain("marchand.secret@example.com");
        assertThat(jdbc.queryForObject(
                        "select count(*) from notifications.outgoing_messages where status = 'SENT'", Integer.class))
                .isEqualTo(2);
    }
}
