package ci.butiki.identity.team;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Invitations d'employés ({@code butiki.team.*}).
 *
 * @param invitationTtl durée de validité d'un lien
 * @param invitationsPerHour envois (invitations et renvois) par boutique
 * @param resendDelay délai avant de pouvoir renvoyer une invitation
 * @param maxResends renvois par invitation
 * @param previewsPerHour lectures d'un lien par adresse IP
 * @param acceptancesPerHour essais d'acceptation par compte
 * @param smsEnabled envoi du lien par SMS aux invités par téléphone ; sinon le propriétaire le partage lui-même
 * @param backofficeUrl adresse du back-office vue par le navigateur
 */
@ConfigurationProperties("butiki.team")
record TeamProperties(
        @DefaultValue("7d") Duration invitationTtl,
        @DefaultValue("10") long invitationsPerHour,
        @DefaultValue("60s") Duration resendDelay,
        @DefaultValue("3") int maxResends,
        @DefaultValue("30") long previewsPerHour,
        @DefaultValue("20") long acceptancesPerHour,
        @DefaultValue("false") boolean smsEnabled,
        @DefaultValue("http://localhost:5174") String backofficeUrl) {}
