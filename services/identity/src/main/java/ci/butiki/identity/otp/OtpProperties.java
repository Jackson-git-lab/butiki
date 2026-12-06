package ci.butiki.identity.otp;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Réglages des codes à usage unique ({@code butiki.otp}).
 *
 * @param codeTtl durée de vie d'un code
 * @param maxAttempts codes faux tolérés avant le blocage
 * @param lockDuration durée du blocage après trop de codes faux
 * @param resendDelay délai minimal entre deux envois au même numéro
 * @param window fenêtre des compteurs d'envois et de vérifications
 * @param maxSendsPerPhone envois au même numéro par fenêtre
 * @param maxSendsPerIp envois depuis la même adresse IP par fenêtre
 * @param maxVerificationsPerIp vérifications depuis la même adresse IP par fenêtre
 * @param hmacKey clé secrète des empreintes (codes et clés Valkey)
 */
@ConfigurationProperties("butiki.otp")
public record OtpProperties(
        Duration codeTtl,
        int maxAttempts,
        Duration lockDuration,
        Duration resendDelay,
        Duration window,
        int maxSendsPerPhone,
        int maxSendsPerIp,
        int maxVerificationsPerIp,
        String hmacKey) {}
