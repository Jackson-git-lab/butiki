package ci.butiki.notifications.mail;

/**
 * Un e-mail à envoyer.
 *
 * @param to adresse du destinataire
 * @param subject objet, sur une ligne
 * @param body corps en texte brut
 */
public record MailMessage(String to, String subject, String body) {}
