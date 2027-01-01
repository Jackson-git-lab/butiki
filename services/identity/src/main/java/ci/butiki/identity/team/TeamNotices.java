package ci.butiki.identity.team;

import ci.butiki.identity.account.StaffProfile;
import ci.butiki.identity.mail.MailSender;
import ci.butiki.identity.sms.SmsSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * E-mails (et SMS, s'ils sont activés) de l'équipe, envoyés après le commit. Un envoi qui échoue ne défait rien : il
 * est journalisé sans le contact ni le lien, et le propriétaire renvoie ou partage lui-même.
 */
@Component
class TeamNotices {

    private static final Logger log = LoggerFactory.getLogger(TeamNotices.class);

    private final MailSender mail;
    private final ObjectProvider<SmsSender> sms;
    private final TeamProperties properties;

    TeamNotices(MailSender mail, ObjectProvider<SmsSender> sms, TeamProperties properties) {
        this.mail = mail;
        this.sms = sms;
        this.properties = properties;
    }

    /** @return vrai si le lien est parti par e-mail ou SMS */
    boolean invited(String email, String phone, String shopName, StaffProfile profile, String link, boolean english) {
        try {
            if (email != null) {
                long days = properties.invitationTtl().toDays();
                mail.send(
                        email,
                        english ? "You are invited to join " + shopName : "Invitation à rejoindre " + shopName,
                        english
                                ? "Hello,\n\nYou are invited to join the team of " + shopName + " on Butiki, as "
                                        + label(profile, true) + ".\n\nSign in with this e-mail address and accept the"
                                        + " invitation:\n" + link + "\n\nThe link works once and expires in " + days
                                        + " days. If you were not expecting it, ignore this message.\n\nButiki\n"
                                : "Bonjour,\n\nVous êtes invité à rejoindre l'équipe de " + shopName
                                        + " sur Butiki, avec le profil " + label(profile, false)
                                        + ".\n\nConnectez-vous avec cette adresse e-mail et acceptez l'invitation :\n"
                                        + link + "\n\nLe lien ne sert qu'une fois et expire dans " + days
                                        + " jours. Si vous ne l'attendiez pas, ignorez ce message.\n\nButiki\n");
                return true;
            }
            SmsSender sender = sms.getIfAvailable();
            if (properties.smsEnabled() && sender != null && sender.available()) {
                sender.send(phone, (english ? "Butiki: join your team " : "Butiki : rejoignez votre equipe ") + link);
                return true;
            }
        } catch (RuntimeException e) {
            // La cause peut reprendre l'adresse : seul le type d'erreur est journalisé.
            log.warn("Invitation non envoyée : {}", e.getClass().getSimpleName());
        }
        return false;
    }

    void joined(String ownerEmail, String memberName, String shopName, boolean english) {
        if (ownerEmail == null) {
            return;
        }
        try {
            mail.send(
                    ownerEmail,
                    english ? "Someone joined your team" : "Une personne a rejoint votre équipe",
                    english
                            ? "Hello,\n\n" + memberName + " joined the team of " + shopName
                                    + ".\n\nIf this is not expected, remove this person in your shop settings."
                                    + "\n\nButiki\n"
                            : "Bonjour,\n\n" + memberName + " a rejoint l'équipe de " + shopName
                                    + ".\n\nSi ce n'est pas prévu, retirez cette personne dans les paramètres de votre"
                                    + " boutique.\n\nButiki\n");
        } catch (RuntimeException e) {
            log.warn(
                    "Avis d'arrivée dans une équipe non envoyé : {}",
                    e.getClass().getSimpleName());
        }
    }

    private static String label(StaffProfile profile, boolean english) {
        return switch (profile) {
            case SELLER -> english ? "seller" : "Vendeur";
            case ORDER_PREPARER -> english ? "order preparer" : "Préparateur de commandes";
            case MANAGER -> english ? "manager" : "Gérant";
        };
    }
}
