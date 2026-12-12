package ci.butiki.notifications.sms;

import ci.butiki.notifications.SendResult;
import ci.butiki.observability.Masking;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Développement : écrit le SMS dans les journaux au lieu de l'envoyer. Le numéro y est masqué, pas le texte. */
class LoggingSmsSender implements SmsSender {

    static final String PROVIDER = "journal";

    private static final Logger LOG = LoggerFactory.getLogger(LoggingSmsSender.class);

    LoggingSmsSender() {
        LOG.warn("Aucun SMS réel n'est envoyé par « {} » : ils sont écrits dans les journaux", PROVIDER);
    }

    @Override
    public String provider() {
        return PROVIDER;
    }

    @Override
    public SendResult send(SmsMessage message) {
        LOG.info("SMS pour {} : {}", Masking.mask(message.to()), message.text());
        return SendResult.sent(null);
    }
}
