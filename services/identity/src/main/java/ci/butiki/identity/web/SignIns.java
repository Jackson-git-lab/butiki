package ci.butiki.identity.web;

import ci.butiki.identity.otp.OtpService.OtpVerified;
import ci.butiki.identity.session.SessionService;
import ci.butiki.identity.session.SessionService.Tokens;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/** Fin commune des connexions (code, Google) : ouvre la session et pose les cookies. */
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
        var headers = new HttpHeaders();
        var tokens = openSession(verified.accountId(), request, headers);
        long expiresIn = Duration.between(clock.instant(), tokens.accessToken().expiresAt())
                .toSeconds();
        return ResponseEntity.ok()
                .headers(headers)
                .body(new SignedIn(verified.accountId(), verified.newAccount(), expiresIn));
    }

    /** Connexion terminée par une navigation (retour de Google) : cookies posés, puis redirection vers le site. */
    ResponseEntity<Void> openAndRedirect(UUID accountId, HttpServletRequest request, URI location) {
        var headers = new HttpHeaders();
        openSession(accountId, request, headers);
        headers.setLocation(location);
        headers.setCacheControl(CacheControl.noStore());
        return ResponseEntity.status(HttpStatus.FOUND).headers(headers).build();
    }

    private Tokens openSession(UUID accountId, HttpServletRequest request, HttpHeaders headers) {
        var tokens = sessions.open(accountId, request.getHeader(HttpHeaders.USER_AGENT));
        cookies.write(headers, tokens);
        return tokens;
    }
}
