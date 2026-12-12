package ci.butiki.notifications.mail;

import ci.butiki.notifications.SendResult;
import ci.butiki.observability.Masking;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Écrit l'e-mail dans les journaux au lieu de l'envoyer ; l'adresse y est masquée, pas le texte. */
class LoggingMailSender implements MailSender {

    static final String PROVIDER = "journal";

    private static final Logger LOG = LoggerFactory.getLogger(LoggingMailSender.class);

    LoggingMailSender() {
        LOG.warn("Aucun e-mail réel n'est envoyé : ils sont écrits dans les journaux (butiki.mail.provider=journal)");
    }

    @Override
    public String provider() {
        return PROVIDER;
    }

    @Override
    public SendResult send(MailMessage message) {
        LOG.info("E-mail pour {} : {}\n{}", Masking.mask(message.to()), message.subject(), message.body());
        return SendResult.sent(null);
    }
}
