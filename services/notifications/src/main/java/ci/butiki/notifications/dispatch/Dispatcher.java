package ci.butiki.notifications.dispatch;

import ci.butiki.notifications.Channel;
import ci.butiki.notifications.NotificationsMetrics;
import ci.butiki.notifications.NotificationsProperties;
import ci.butiki.notifications.SendResult;
import ci.butiki.notifications.mail.MailMessage;
import ci.butiki.notifications.mail.MailSender;
import ci.butiki.notifications.sms.SmsMessage;
import ci.butiki.notifications.sms.SmsRouter;
import ci.butiki.notifications.sms.SmsSender;
import ci.butiki.notifications.template.TemplateCatalog;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Répartiteur : envoie les messages de {@code outgoing_messages}. À chaque passage il réserve un lot (bail court,
 * validé tout de suite) puis envoie HORS transaction, message par message, et note le résultat. Plusieurs instances
 * peuvent tourner : les lots ne se recouvrent pas.
 *
 * <p>Échec passager : nouvel essai après un délai croissant ({@link RetryPolicy}), jusqu'à {@code max-attempts}.
 * Échec définitif, ou essais épuisés : repli par e-mail s'il y a une adresse, sinon {@code FAILED}. Rien n'est envoyé
 * après {@code expires_at}. Si l'instance plante pendant le bail, un autre répartiteur reprend le message à la fin du
 * bail : un double envoi est possible et accepté (livraison « au moins une fois »).
 *
 * <p>Les journaux ne portent que l'identifiant du message et le repère masqué du destinataire.
 */
public class Dispatcher {

    private static final Logger LOG = LoggerFactory.getLogger(Dispatcher.class);

    private final OutgoingMessageStore store;
    private final SmsRouter router;
    private final MailSender mailSender;
    private final TemplateCatalog templates;
    private final RetryPolicy retryPolicy;
    private final NotificationsMetrics metrics;
    private final NotificationsProperties.Dispatcher settings;
    private final Clock clock;

    public Dispatcher(
            OutgoingMessageStore store,
            SmsRouter router,
            MailSender mailSender,
            TemplateCatalog templates,
            RetryPolicy retryPolicy,
            NotificationsMetrics metrics,
            NotificationsProperties.Dispatcher settings,
            Clock clock) {
        this.store = store;
        this.router = router;
        this.mailSender = mailSender;
        this.templates = templates;
        this.retryPolicy = retryPolicy;
        this.metrics = metrics;
        this.settings = settings;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${butiki.notifications.dispatcher.interval:2s}")
    public void run() {
        try {
            List<OutgoingMessage> batch = store.reserve(settings.batchSize(), settings.lease(), clock.instant());
            for (OutgoingMessage message : batch) {
                dispatch(message);
            }
        } catch (RuntimeException e) {
            // Base indisponible : on réessaiera au prochain passage ; les baux réservés expireront d'eux-mêmes.
            LOG.warn("Passage du répartiteur interrompu : {}", e.toString());
        }
    }

    private void dispatch(OutgoingMessage message) {
        Instant now = clock.instant();
        if (!message.expiresAt().isAfter(now)) {
            store.fail(message, null, "expired");
            metrics.message(message.channel(), "none", "expired");
            LOG.warn("Message {} ({}) expiré sans avoir été envoyé", message.id(), message.hint());
            return;
        }
        if (message.channel() == Channel.SMS) {
            sendSms(message);
        } else {
            sendMail(message);
        }
    }

    private void sendSms(OutgoingMessage message) {
        Optional<SmsSender> route = router.route(message.recipient());
        if (route.isEmpty()) {
            giveUp(message, "none", "no-route", "skipped");
            return;
        }
        SmsSender sender = route.get();
        SendResult result;
        try {
            String text = templates.sms(message.template(), message.locale(), message.variables());
            result = metrics.timeSend(
                    sender.provider(),
                    () -> sender.send(new SmsMessage(message.recipient(), text, router.senderName())));
        } catch (IllegalArgumentException e) {
            result = SendResult.permanentFailure("template");
        } catch (RuntimeException e) {
            result = SendResult.transientFailure("error-" + e.getClass().getSimpleName());
        }
        record(message, sender.provider(), result);
    }

    private void sendMail(OutgoingMessage message) {
        SendResult result;
        try {
            TemplateCatalog.Mail mail = templates.mail(message.template(), message.locale(), message.variables());
            result = metrics.timeSend(
                    mailSender.provider(),
                    () -> mailSender.send(new MailMessage(message.recipient(), mail.subject(), mail.body())));
        } catch (IllegalArgumentException e) {
            result = SendResult.permanentFailure("template");
        } catch (RuntimeException e) {
            result = SendResult.transientFailure("error-" + e.getClass().getSimpleName());
        }
        record(message, mailSender.provider(), result);
    }

    private void record(OutgoingMessage message, String provider, SendResult result) {
        Instant now = clock.instant();
        switch (result.status()) {
            case SENT -> {
                store.markSent(message, provider, result.providerMessageId(), now);
                metrics.message(message.channel(), provider, "sent");
                LOG.info("Message {} envoyé à {} ({}, {})", message.id(), message.hint(), message.channel(), provider);
            }
            case PERMANENT -> giveUp(message, provider, result.error(), "failed");
            case TRANSIENT -> {
                int attempts = message.attempts() + (result.counted() ? 1 : 0);
                if (result.counted() && attempts >= settings.maxAttempts()) {
                    giveUp(message, provider, result.error(), "failed");
                    return;
                }
                Instant next = now.plus(retryPolicy.delay(Math.max(attempts, 1)));
                store.reschedule(message, provider, result.error(), next, result.counted());
                LOG.warn(
                        "Message {} à {} : échec passager ({}), nouvel essai à {}",
                        message.id(),
                        message.hint(),
                        result.error(),
                        next);
            }
        }
    }

    /** Plus rien à tenter sur ce canal : repli par e-mail s'il y a une adresse, sinon échec (ou message ignoré). */
    private void giveUp(OutgoingMessage message, String provider, String error, String outcome) {
        if (message.channel() == Channel.SMS && message.fallbackEmail() != null) {
            store.fallBackToEmail(message, provider, error, clock.instant());
            metrics.message(message.channel(), provider, "fallback");
            LOG.warn("Message {} à {} : SMS impossible ({}), repli par e-mail", message.id(), message.hint(), error);
        } else if ("skipped".equals(outcome)) {
            store.skip(message, error);
            metrics.message(message.channel(), provider, "skipped");
            LOG.warn("Message {} à {} ignoré : {}", message.id(), message.hint(), error);
        } else {
            store.fail(message, provider, error);
            metrics.message(message.channel(), provider, "failed");
            LOG.warn("Message {} à {} en échec : {}", message.id(), message.hint(), error);
        }
    }
}
