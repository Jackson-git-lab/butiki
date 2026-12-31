package ci.butiki.identity.privacy;

import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.mail.MailSender;
import ci.butiki.identity.sms.SmsSender;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Avis envoyé quand les données d'un compte sont exportées : par e-mail, ou par SMS si le compte n'a pas d'adresse.
 * Un avis qui ne part pas ne bloque pas l'export : il est seulement journalisé.
 */
@Component
class ExportNotices {

    private static final Logger log = LoggerFactory.getLogger(ExportNotices.class);

    private final AccountRepository accounts;
    private final SmsSender sms;
    private final MailSender mail;

    ExportNotices(AccountRepository accounts, SmsSender sms, MailSender mail) {
        this.accounts = accounts;
        this.sms = sms;
        this.mail = mail;
    }

    void send(UUID accountId) {
        try {
            Account account = accounts.findById(accountId).orElseThrow();
            boolean english = "en".equals(Locale.of(account.locale()).getLanguage());
            account.email()
                    .ifPresentOrElse(
                            email -> mail.send(email, subject(english), body(english)),
                            () -> account.phone().ifPresent(phone -> sms.send(phone, shortText(english))));
        } catch (RuntimeException e) {
            // Sans le message de l'erreur : un fournisseur peut y répéter l'adresse ou le numéro.
            log.warn("Avis d'export non envoyé ({})", e.getClass().getSimpleName());
        }
    }

    static String subject(boolean english) {
        return english ? "Your data was exported" : "Vos données ont été exportées";
    }

    static String body(boolean english) {
        return english ? """
                Hello,

                A copy of the personal data of your Butiki account was just requested.

                If this was not you, sign in again and check your account right away.

                Butiki
                """ : """
                Bonjour,

                Une copie des données personnelles de votre compte Butiki vient d'être demandée.

                Si ce n'est pas vous, reconnectez-vous et vérifiez votre compte sans attendre.

                Butiki
                """;
    }

    /** Version SMS : alphabet GSM 7 bits, un seul message. */
    static String shortText(boolean english) {
        return english
                ? "Butiki: a copy of your account data was requested. Not you? Check your account."
                : "Butiki : une copie de vos donnees a ete demandee. Pas vous ? Verifiez votre compte.";
    }
}
