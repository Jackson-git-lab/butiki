package ci.butiki.identity.mail;

/**
 * Envoi d'un e-mail. Le service ne connaît que cette interface : SMTP (Mailpit en développement) ou journal se
 * choisit par configuration ({@code butiki.mail.provider}).
 */
public interface MailSender {

    /**
     * @param to adresse normalisée
     * @param subject objet, sur une ligne
     * @param text corps en texte brut
     */
    void send(String to, String subject, String text);
}
