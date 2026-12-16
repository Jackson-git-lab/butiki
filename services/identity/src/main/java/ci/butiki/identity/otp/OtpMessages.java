package ci.butiki.identity.otp;

import java.time.Duration;
import java.util.Locale;

/**
 * Textes du SMS et de l'e-mail qui portent le code.
 *
 * <p>SMS : alphabet GSM 7 bits (« à » et « é » en font partie, pas « ê » ni l'apostrophe courbe) et moins de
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

    static String payoutNumberSms(String code, Duration ttl, Locale locale) {
        long minutes = ttl.toMinutes();
        return "en".equals(locale.getLanguage())
                ? "Butiki: code " + code + " to receive your shop's payments on this number. Expires in " + minutes
                        + " min. Never share it."
                : "Butiki : code " + code + " pour recevoir l'argent de la boutique sur ce numéro. Expire dans "
                        + minutes + " min. Ne le donnez à personne.";
    }

    record Mail(String subject, String text) {}

    /** Le code est dans l'objet : il se lit dans la notification, sans ouvrir l'e-mail. */
    static Mail email(String code, Duration ttl, Locale locale) {
        long minutes = ttl.toMinutes();
        if ("en".equals(locale.getLanguage())) {
            return new Mail(code + " is your Butiki code", """
                    Hello,

                    Your sign-in code is %s. It expires in %d minutes.

                    Never share it: Butiki will never ask you for it.
                    If you did not request it, ignore this e-mail.

                    Butiki
                    """.formatted(code, minutes));
        }
        return new Mail(code + " est votre code Butiki", """
                Bonjour,

                Votre code de connexion est %s. Il expire dans %d minutes.

                Ne le donnez à personne : Butiki ne vous le demandera jamais.
                Si vous ne l'avez pas demandé, ignorez cet e-mail.

                Butiki
                """.formatted(code, minutes));
    }
}
