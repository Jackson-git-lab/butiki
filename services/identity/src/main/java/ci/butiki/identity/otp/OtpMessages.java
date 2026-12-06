package ci.butiki.identity.otp;

import java.time.Duration;
import java.util.Locale;

/**
 * Texte du SMS : alphabet GSM 7 bits (« à » et « é » en font partie, pas « ê » ni l'apostrophe courbe) et moins de
 * 160 caractères, sinon le message est découpé et facturé deux ou trois fois.
 */
final class OtpMessages {

    private OtpMessages() {}

    static String sms(String code, Duration ttl, Locale locale) {
        long minutes = ttl.toMinutes();
        return "en".equals(locale.getLanguage())
                ? "Butiki: your code is " + code + ". It expires in " + minutes + " min. Never share it."
                : "Butiki : votre code est " + code + ". Il expire dans " + minutes + " min. Ne le donnez à personne.";
    }
}
