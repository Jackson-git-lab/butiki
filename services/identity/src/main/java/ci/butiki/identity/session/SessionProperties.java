package ci.butiki.identity.session;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Réglages des sessions et des jetons de rafraîchissement ({@code butiki.session}).
 *
 * @param refreshTokenTtl durée de vie d'un jeton de rafraîchissement, recomptée à chaque échange
 * @param reuseGrace délai pendant lequel un jeton tout juste échangé est refusé sans fermer la session (deux onglets
 *     qui rafraîchissent en même temps) ; au-delà, son retour est traité comme un vol
 */
@ConfigurationProperties("butiki.session")
public record SessionProperties(Duration refreshTokenTtl, Duration reuseGrace) {}
