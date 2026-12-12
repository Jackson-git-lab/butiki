package ci.butiki.notifications.template;

import java.util.Map;

/**
 * Gabarits des messages. Aujourd'hui des fichiers du classpath ; les gabarits propres à chaque boutique viendront
 * d'une autre implémentation (en base).
 */
public interface TemplateCatalog {

    /** Texte du SMS : alphabet GSM 7 bits, 160 caractères au plus. */
    String sms(String template, String locale, Map<String, String> variables);

    /** Objet et corps de l'e-mail. */
    Mail mail(String template, String locale, Map<String, String> variables);

    record Mail(String subject, String body) {}
}
