package ci.butiki.identity.payout;

import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.mail.MailSender;
import ci.butiki.identity.sms.SmsSender;
import java.net.URI;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Alerte envoyée quand le numéro qui reçoit l'argent d'une boutique va changer : à l'ancien numéro et au
 * propriétaire, avec le lien qui annule. Sans e-mail, le propriétaire est prévenu par SMS.
 */
@Service
public class PayoutNumberNotices {

    private final AccountRepository accounts;
    private final SmsSender sms;
    private final MailSender mail;

    PayoutNumberNotices(AccountRepository accounts, SmsSender sms, MailSender mail) {
        this.accounts = accounts;
        this.sms = sms;
        this.mail = mail;
    }

    public void send(UUID ownerId, String previousNumber, String newNumberMasked, URI cancelUrl) {
        Account owner = accounts.findById(ownerId).orElseThrow();
        Locale locale = Locale.of(owner.locale());
        boolean english = "en".equals(locale.getLanguage());
        String text = english
                ? "Butiki: your payout number is changing. Not you? Cancel: " + cancelUrl
                : "Butiki : le numéro de vos reversements va changer. Pas vous ? Annulez : " + cancelUrl;

        sms.send(previousNumber, text);
        owner.email()
                .ifPresentOrElse(
                        email -> mail.send(
                                email,
                                english ? "Your payout number is changing" : "Le numéro de vos reversements va changer",
                                body(newNumberMasked, cancelUrl, english)),
                        () -> owner.phone()
                                .filter(phone -> !phone.equals(previousNumber))
                                .ifPresent(phone -> sms.send(phone, text)));
    }

    private static String body(String newNumberMasked, URI cancelUrl, boolean english) {
        return english ? """
                Hello,

                The Wave number receiving your shop's money is changing to %s. Payouts are on hold for 24 hours.

                If you did not request this, cancel it here: %s
                Then sign in again and check your account.

                Butiki
                """.formatted(newNumberMasked, cancelUrl) : """
                Bonjour,

                Le numéro Wave qui reçoit l'argent de votre boutique va devenir %s. Les reversements sont suspendus 24 h.

                Si vous n'êtes pas à l'origine de cette demande, annulez-la ici : %s
                Puis reconnectez-vous et vérifiez votre compte.

                Butiki
                """.formatted(newNumberMasked, cancelUrl);
    }
}
