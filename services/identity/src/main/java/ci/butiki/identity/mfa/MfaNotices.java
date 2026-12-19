package ci.butiki.identity.mfa;

import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.mail.MailSender;
import ci.butiki.identity.sms.SmsSender;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Alerte envoyée quand la sécurité d'un compte change : validation en deux étapes activée ou désactivée, code de
 * secours utilisé, compte bloqué après trop de codes faux. Par e-mail, ou par SMS si le compte n'a pas d'adresse.
 * Une alerte qui ne part pas ne défait pas l'opération : elle est seulement journalisée.
 */
@Service
class MfaNotices {

    enum Kind {
        ENABLED,
        DISABLED,
        RECOVERY_CODE_USED,
        LOCKED
    }

    private static final Logger log = LoggerFactory.getLogger(MfaNotices.class);

    private final AccountRepository accounts;
    private final SmsSender sms;
    private final MailSender mail;

    MfaNotices(AccountRepository accounts, SmsSender sms, MailSender mail) {
        this.accounts = accounts;
        this.sms = sms;
        this.mail = mail;
    }

    void send(UUID accountId, Kind kind) {
        try {
            Account account = accounts.findById(accountId).orElseThrow();
            boolean english = "en".equals(Locale.of(account.locale()).getLanguage());
            account.email()
                    .ifPresentOrElse(
                            email -> mail.send(email, subject(kind, english), body(kind, english)),
                            () -> account.phone().ifPresent(phone -> sms.send(phone, shortText(kind, english))));
        } catch (RuntimeException e) {
            log.warn("Alerte de sécurité {} non envoyée", kind, e);
        }
    }

    static String subject(Kind kind, boolean english) {
        return switch (kind) {
            case ENABLED -> english ? "Two-step verification is on" : "Validation en deux étapes activée";
            case DISABLED -> english ? "Two-step verification is off" : "Validation en deux étapes désactivée";
            case RECOVERY_CODE_USED -> english ? "A recovery code was used" : "Un code de secours a été utilisé";
            case LOCKED -> english ? "Too many wrong codes" : "Trop de codes incorrects";
        };
    }

    static String body(Kind kind, boolean english) {
        String what = english
                ? switch (kind) {
                    case ENABLED -> "Two-step verification was turned on for your Butiki account.";
                    case DISABLED -> "Two-step verification was turned off for your Butiki account.";
                    case RECOVERY_CODE_USED -> "One of your recovery codes was used on your Butiki account.";
                    case LOCKED ->
                        "Several wrong codes were entered on your Butiki account. Further attempts are blocked for a while.";
                }
                : switch (kind) {
                    case ENABLED -> "La validation en deux étapes vient d'être activée sur votre compte Butiki.";
                    case DISABLED -> "La validation en deux étapes vient d'être désactivée sur votre compte Butiki.";
                    case RECOVERY_CODE_USED ->
                        "Un de vos codes de secours vient d'être utilisé sur votre compte Butiki.";
                    case LOCKED ->
                        "Plusieurs codes incorrects ont été saisis sur votre compte Butiki. Les essais sont bloqués un moment.";
                };
        return english
                ? "Hello,\n\n" + what
                        + "\n\nIf this was not you, sign in again and check your account right away.\n\nButiki\n"
                : "Bonjour,\n\n" + what
                        + "\n\nSi ce n'est pas vous, reconnectez-vous et vérifiez votre compte sans attendre.\n\nButiki\n";
    }

    /** Version SMS : alphabet GSM 7 bits, un seul message. */
    static String shortText(Kind kind, boolean english) {
        return english
                ? switch (kind) {
                    case ENABLED -> "Butiki: two-step verification is now on. Not you? Sign in and check your account.";
                    case DISABLED ->
                        "Butiki: two-step verification was turned off. Not you? Sign in and check your account.";
                    case RECOVERY_CODE_USED ->
                        "Butiki: a recovery code was used. Not you? Sign in and check your account.";
                    case LOCKED ->
                        "Butiki: too many wrong codes, attempts are blocked for a while. Not you? Check your account.";
                }
                : switch (kind) {
                    case ENABLED ->
                        "Butiki : la validation en deux etapes est activee. Pas vous ? Verifiez votre compte.";
                    case DISABLED ->
                        "Butiki : la validation en deux etapes est desactivee. Pas vous ? Verifiez votre compte.";
                    case RECOVERY_CODE_USED ->
                        "Butiki : un code de secours a ete utilise. Pas vous ? Verifiez votre compte.";
                    case LOCKED ->
                        "Butiki : trop de codes incorrects, essais bloques un moment. Pas vous ? Verifiez votre compte.";
                };
    }
}
