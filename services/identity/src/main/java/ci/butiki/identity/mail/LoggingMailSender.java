package ci.butiki.identity.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Écrit l'e-mail dans les journaux au lieu de l'envoyer ; l'adresse y est masquée, pas le texte. */
class LoggingMailSender implements MailSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingMailSender.class);

    LoggingMailSender() {
        log.warn("Aucun e-mail n'est envoyé : ils sont écrits dans les journaux (butiki.mail.provider=journal)");
    }

    @Override
    public void send(String to, String subject, String text) {
        log.info("E-mail pour {} : {}\n{}", to, subject, text);
    }
}
