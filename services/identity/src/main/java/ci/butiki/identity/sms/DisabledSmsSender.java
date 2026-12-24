package ci.butiki.identity.sms;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Aucun fournisseur : rien n'est envoyé, et ni le numéro ni le texte ne sont écrits dans les journaux. */
class DisabledSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(DisabledSmsSender.class);

    DisabledSmsSender() {
        log.warn("Aucun fournisseur SMS (butiki.sms.provider=none) : connexion par téléphone désactivée");
    }

    @Override
    public void send(String phone, String text) {
        log.warn("SMS non envoyé : aucun fournisseur");
    }

    @Override
    public boolean available() {
        return false;
    }
}
