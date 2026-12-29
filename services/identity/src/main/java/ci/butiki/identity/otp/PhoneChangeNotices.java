package ci.butiki.identity.otp;

import ci.butiki.identity.mail.MailSender;
import ci.butiki.identity.sms.SmsSender;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Alerte envoyée quand le numéro de connexion d'un compte change : à l'ancien numéro et à l'adresse e-mail, quand ils
 * existent. Un envoi qui échoue ne défait pas le changement et n'empêche pas l'autre : il est seulement journalisé.
 */
@Component
class PhoneChangeNotices {

    private static final Logger log = LoggerFactory.getLogger(PhoneChangeNotices.class);

    private final SmsSender sms;
    private final MailSender mail;

    PhoneChangeNotices(SmsSender sms, MailSender mail) {
        this.sms = sms;
        this.mail = mail;
    }

    void send(String previousPhone, String email, String newPhone, String locale) {
        boolean english = "en".equals(Locale.of(locale).getLanguage());
        if (previousPhone != null) {
            attempt(() -> sms.send(previousPhone, shortText(english)));
        }
        if (email != null) {
            // Les deux derniers chiffres suffisent au titulaire pour reconnaître son numéro.
            String ending = newPhone.substring(newPhone.length() - 2);
            attempt(() -> mail.send(email, subject(english), body(ending, english)));
        }
    }

    private static void attempt(Runnable send) {
        try {
            send.run();
        } catch (RuntimeException e) {
            // Sans le message de l'erreur : un fournisseur peut y répéter l'adresse ou le numéro.
            log.warn(
                    "Alerte de changement de numéro non envoyée ({})",
                    e.getClass().getSimpleName());
        }
    }

    static String subject(boolean english) {
        return english ? "Your sign-in number has changed" : "Votre numéro de connexion a changé";
    }

    static String body(String ending, boolean english) {
        return english ? """
                Hello,

                The phone number used to sign in to your Butiki account is now a number ending in %s. Your other devices have been signed out.

                If this was not you, sign in by e-mail right away and contact Butiki support.

                Butiki
                """.formatted(ending) : """
                Bonjour,

                Le numéro de connexion de votre compte Butiki est désormais un numéro qui se termine par %s. Vos autres appareils ont été déconnectés.

                Si ce n'est pas vous, connectez-vous par e-mail sans attendre et contactez l'assistance Butiki.

                Butiki
                """.formatted(ending);
    }

    /** Version SMS : alphabet GSM 7 bits, un seul message. */
    static String shortText(boolean english) {
        return english
                ? "Butiki: the sign-in number of your account has changed. Not you? Contact Butiki support."
                : "Butiki : le numero de connexion de votre compte a change. Pas vous ? Contactez Butiki.";
    }
}
