package ci.butiki.notifications.sms;

import ci.butiki.notifications.SendResult;

/**
 * Envoi d'un SMS par un fournisseur. Le worker ne connaît que cette interface : {@link SmsRouter} choisit le
 * fournisseur d'après le pays du numéro. Un échec attendu se rend par {@link SendResult}, pas par une exception.
 */
public interface SmsSender {

    /** Nom du fournisseur, tel qu'on l'écrit dans la configuration ({@code butiki.sms.routes}) : « orange-ci »… */
    String provider();

    SendResult send(SmsMessage message);
}
