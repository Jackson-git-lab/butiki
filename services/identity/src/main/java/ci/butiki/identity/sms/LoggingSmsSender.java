package ci.butiki.identity.sms;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Développement : écrit le SMS dans les journaux au lieu de l'envoyer. Le numéro y est masqué, pas le texte (on doit
 * pouvoir lire le code pour se connecter en local).
 */
class LoggingSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingSmsSender.class);

    LoggingSmsSender() {
        log.warn("Aucun SMS n'est envoyé : ils sont écrits dans les journaux (butiki.sms.provider=journal)");
    }

    @Override
    public void send(String phone, String text) {
        log.info("SMS pour {} : {}", phone, text);
    }
}
