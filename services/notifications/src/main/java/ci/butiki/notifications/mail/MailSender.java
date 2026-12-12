package ci.butiki.notifications.mail;

import ci.butiki.notifications.SendResult;

/**
 * Envoi d'un e-mail. Le worker ne connaît que cette interface : SMTP (Mailpit en développement) ou journal, choisi par
 * {@code butiki.mail.provider}. Un échec attendu se rend par {@link SendResult}.
 */
public interface MailSender {

    /** Nom du fournisseur, pour les compteurs et le suivi : « smtp » ou « journal ». */
    String provider();

    SendResult send(MailMessage message);
}
