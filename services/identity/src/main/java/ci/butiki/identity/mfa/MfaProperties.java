package ci.butiki.identity.mfa;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Réglages de la validation en deux étapes ({@code butiki.mfa}).
 *
 * @param issuer nom affiché par l'application d'authentification
 * @param setupTtl durée de validité d'une activation commencée
 * @param recentLogin ancienneté maximale de la connexion pour activer, désactiver ou renouveler les codes
 * @param maxAttempts codes faux (TOTP et secours confondus) tolérés avant le blocage
 * @param lockDuration durée du premier blocage ; elle double à chaque nouveau blocage
 * @param maxLockDuration plafond du blocage, et délai au bout duquel les blocages passés sont oubliés
 * @param reencryptCron heure du rechiffrement des secrets dont la clé n'est plus la clé active
 * @param recoveryHmacKey clé HMAC des codes de secours et des empreintes d'adresses IP, distincte de celle des codes
 *     à usage unique
 */
@ConfigurationProperties("butiki.mfa")
public record MfaProperties(
        String issuer,
        Duration setupTtl,
        Duration recentLogin,
        int maxAttempts,
        Duration lockDuration,
        Duration maxLockDuration,
        String reencryptCron,
        String recoveryHmacKey) {

    /** Blocage numéro {@code n} (1 pour le premier) : 15 min, 30 min, 1 h… sans dépasser le plafond. */
    Duration lockDuration(long n) {
        Duration duration = lockDuration;
        for (long i = 1; i < n && duration.compareTo(maxLockDuration) < 0; i++) {
            duration = duration.multipliedBy(2);
        }
        return duration.compareTo(maxLockDuration) > 0 ? maxLockDuration : duration;
    }

    @Override
    public String toString() {
        return "MfaProperties[issuer=" + issuer + ", setupTtl=" + setupTtl + ", recentLogin=" + recentLogin + "]";
    }
}
