package ci.butiki.identity.privacy;

import ci.butiki.identity.mail.MailSender;
import ci.butiki.identity.sms.SmsSender;
import java.net.URI;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Avis d'une suppression de compte, à tous les contacts du titulaire. Un avis qui ne part pas ne défait rien : il est
 * seulement journalisé, sans le contact.
 */
@Component
class DeletionNotices {

    /** Les contacts sont lus avant que le compte disparaisse. */
    record Contacts(String email, String phone, String locale) {

        boolean english() {
            return "en".equals(Locale.of(locale).getLanguage());
        }
    }

    private static final Logger log = LoggerFactory.getLogger(DeletionNotices.class);

    private final SmsSender sms;
    private final MailSender mail;

    DeletionNotices(SmsSender sms, MailSender mail) {
        this.sms = sms;
        this.mail = mail;
    }

    void requested(Contacts to, Instant executeAt, URI cancelLink) {
        boolean english = to.english();
        String date = DateTimeFormatter.ofPattern("d MMMM yyyy", english ? Locale.ENGLISH : Locale.FRENCH)
                .format(executeAt.atZone(ZoneOffset.UTC));
        send(
                to,
                english ? "Your account will be deleted" : "Votre compte va être supprimé",
                english
                        ? "Hello,\n\nThe deletion of your Butiki account was requested. It will start on " + date
                                + " and cannot be undone after that.\n\nTo keep your account, cancel here before then:\n"
                                + cancelLink
                                + "\n\nButiki\n"
                        : "Bonjour,\n\nLa suppression de votre compte Butiki a été demandée. Elle commencera le " + date
                                + " et ne pourra plus être annulée.\n\nPour garder votre compte, annulez ici avant cette"
                                + " date :\n" + cancelLink + "\n\nButiki\n",
                // Version SMS : alphabet GSM 7 bits, sans accent.
                (english
                                ? "Butiki: your account will be deleted soon. Cancel: "
                                : "Butiki : votre compte va etre supprime. Annuler : ")
                        + cancelLink);
    }

    void blocked(Contacts to) {
        boolean english = to.english();
        send(
                to,
                english ? "Your account was not deleted" : "Votre compte n'a pas été supprimé",
                english
                        ? "Hello,\n\nYour Butiki account could not be deleted yet, and you can keep using it. Sign in to"
                                + " see why, then ask again.\n\nButiki\n"
                        : "Bonjour,\n\nVotre compte Butiki n'a pas encore pu être supprimé et reste utilisable."
                                + " Connectez-vous pour voir pourquoi, puis refaites la demande.\n\nButiki\n",
                english
                        ? "Butiki: your account was not deleted. Sign in to see why."
                        : "Butiki : votre compte n'a pas ete supprime. Connectez-vous pour voir pourquoi.");
    }

    void completed(Contacts to) {
        boolean english = to.english();
        send(
                to,
                english ? "Your account was deleted" : "Votre compte a été supprimé",
                english
                        ? "Hello,\n\nYour Butiki account was deleted. Invoices and order amounts are kept, without your"
                                + " identity where possible.\n\nButiki\n"
                        : "Bonjour,\n\nVotre compte Butiki a été supprimé. Les factures et les montants des commandes sont"
                                + " conservés, sans votre identité quand c'est possible.\n\nButiki\n",
                english ? "Butiki: your account was deleted." : "Butiki : votre compte a ete supprime.");
    }

    private void send(Contacts to, String subject, String body, String shortText) {
        if (to.email() != null) {
            attempt(() -> mail.send(to.email(), subject, body));
        }
        if (to.phone() != null) {
            attempt(() -> sms.send(to.phone(), shortText));
        }
    }

    private static void attempt(Runnable sending) {
        try {
            sending.run();
        } catch (RuntimeException e) {
            // Sans le message de l'erreur : un fournisseur peut y répéter l'adresse ou le numéro.
            log.warn("Avis de suppression non envoyé ({})", e.getClass().getSimpleName());
        }
    }
}
