package ci.butiki.identity.web;

import ci.butiki.identity.otp.OtpService.OtpVerified;
import ci.butiki.identity.session.SessionService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/** Fin commune des connexions par code : ouvre la session et pose les cookies. */
@Component
class SignIns {

    /** Les jetons sont dans les cookies ; {@code expiresInSeconds} dit quand rafraîchir le jeton d'accès. */
    record SignedIn(UUID accountId, boolean newAccount, long expiresInSeconds) {}

    private final SessionService sessions;
    private final SessionCookies cookies;
    private final Clock clock;

    SignIns(SessionService sessions, SessionCookies cookies, Clock clock) {
        this.sessions = sessions;
        this.cookies = cookies;
        this.clock = clock;
    }

    ResponseEntity<SignedIn> open(OtpVerified verified, HttpServletRequest request) {
        var tokens = sessions.open(verified.accountId(), request.getHeader(HttpHeaders.USER_AGENT));
        var headers = new HttpHeaders();
        cookies.write(headers, tokens);
        long expiresIn = Duration.between(clock.instant(), tokens.accessToken().expiresAt())
                .toSeconds();
        return ResponseEntity.ok()
                .headers(headers)
                .body(new SignedIn(verified.accountId(), verified.newAccount(), expiresIn));
    }
}
