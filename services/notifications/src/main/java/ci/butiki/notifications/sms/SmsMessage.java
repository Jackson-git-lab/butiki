package ci.butiki.notifications.sms;

/**
 * Un SMS à envoyer.
 *
 * @param to numéro au format E.164
 * @param text texte en alphabet GSM 7 bits, 160 caractères au plus
 * @param senderName nom d'expéditeur alphanumérique (11 caractères au plus)
 */
public record SmsMessage(String to, String text, String senderName) {}
