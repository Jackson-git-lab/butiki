package ci.butiki.identity.session;

import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Supprime chaque nuit les jetons et les sessions expirés. Les jetons échangés sont gardés jusqu'à leur expiration :
 * c'est grâce à eux qu'on reconnaît un jeton volé qui revient.
 *
 * <p>Plusieurs instances peuvent lancer la purge en même temps : supprimer deux fois les mêmes lignes est sans effet.
 */
@Component
class SessionPurge {

    private static final Logger log = LoggerFactory.getLogger(SessionPurge.class);

    private final SessionRepository sessions;
    private final RefreshTokenRepository refreshTokens;
    private final Clock clock;

    SessionPurge(SessionRepository sessions, RefreshTokenRepository refreshTokens, Clock clock) {
        this.sessions = sessions;
        this.refreshTokens = refreshTokens;
        this.clock = clock;
    }

    @Scheduled(cron = "${butiki.session.purge-cron}")
    @Transactional
    public void purge() {
        Instant now = clock.instant();
        int tokens = refreshTokens.deleteExpired(now);
        int expired = sessions.deleteExpired(now);
        log.info("Purge : {} jetons et {} sessions expirés supprimés", tokens, expired);
    }
}
