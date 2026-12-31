package ci.butiki.identity.otp;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Réglages des codes à usage unique ({@code butiki.otp}), communs au SMS et à l'e-mail.
 *
 * @param codeTtl durée de vie d'un code
 * @param maxAttempts codes faux tolérés depuis une même adresse IP avant de bloquer ce couple
 * @param maxAttemptsPerAddress codes faux tolérés toutes adresses IP confondues avant de bloquer le numéro ou
 *     l'adresse e-mail pour tous
 * @param lockDuration durée du premier blocage après trop de codes faux ; elle double à chaque nouveau blocage
 * @param maxLockDuration plafond du blocage ; c'est aussi le temps au bout duquel les blocages passés sont oubliés
 * @param resendDelay délai minimal entre deux envois au même numéro ou à la même adresse
 * @param window fenêtre des compteurs d'envois et de vérifications
 * @param maxSendsPerAddress envois au même numéro ou à la même adresse par fenêtre
 * @param maxSendsPerIp envois depuis la même adresse IP par fenêtre
 * @param maxVerificationsPerIp vérifications depuis la même adresse IP par fenêtre
 * @param hmacKey clé secrète des empreintes (codes et clés Valkey)
 */
@ConfigurationProperties("butiki.otp")
public record OtpProperties(
        Duration codeTtl,
        int maxAttempts,
        int maxAttemptsPerAddress,
        Duration lockDuration,
        Duration maxLockDuration,
        Duration resendDelay,
        Duration window,
        int maxSendsPerAddress,
        int maxSendsPerIp,
        int maxVerificationsPerIp,
        String hmacKey) {

    /** Blocage numéro {@code n} (1 pour le premier) : 15 min, 30 min, 1 h… sans dépasser le plafond. */
    Duration lockDuration(long n) {
        Duration duration = lockDuration;
        for (long i = 1; i < n && duration.compareTo(maxLockDuration) < 0; i++) {
            duration = duration.multipliedBy(2);
        }
        return duration.compareTo(maxLockDuration) > 0 ? maxLockDuration : duration;
    }
}
