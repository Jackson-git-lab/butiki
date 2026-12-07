package ci.butiki.identity.web;

import ci.butiki.identity.otp.OtpService;
import ci.butiki.identity.otp.OtpService.OtpVerified;
import ci.butiki.identity.session.SessionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth/otp")
@Tag(name = "Connexion par SMS")
class OtpController {

    record OtpRequest(@NotBlank @Size(max = 32) String phone) {}

    record OtpRequested(long expiresInSeconds, long resendInSeconds) {}

    record OtpVerification(
            @NotBlank @Size(max = 32) String phone,

            @NotBlank @Pattern(regexp = "\\d{6}", message = "doit contenir 6 chiffres")
            String code) {}

    /** Les jetons sont dans les cookies ; {@code expiresInSeconds} dit quand rafraîchir le jeton d'accès. */
    record SignedIn(UUID accountId, boolean newAccount, long expiresInSeconds) {}

    private final OtpService otp;
    private final SessionService sessions;
    private final SessionCookies cookies;
    private final Clock clock;

    OtpController(OtpService otp, SessionService sessions, SessionCookies cookies, Clock clock) {
        this.otp = otp;
        this.sessions = sessions;
        this.cookies = cookies;
        this.clock = clock;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(
            summary = "Envoyer un code par SMS",
            description = "Même réponse que le numéro ait un compte ou non. 429 avec Retry-After si trop de demandes.")
    OtpRequested request(@Valid @RequestBody OtpRequest body, HttpServletRequest request, Locale locale) {
        var sent = otp.requestCode(body.phone(), ClientIp.of(request), locale);
        return new OtpRequested(sent.expiresIn().toSeconds(), sent.resendIn().toSeconds());
    }

    @PostMapping("/verify")
    @Operation(
            summary = "Vérifier le code",
            description = "Crée le compte à la première connexion, ouvre une session et pose les cookies"
                    + " butiki_access et butiki_refresh. 5 codes faux bloquent le numéro 15 minutes.")
    ResponseEntity<SignedIn> verify(@Valid @RequestBody OtpVerification body, HttpServletRequest request) {
        OtpVerified verified = otp.verifyCode(body.phone(), body.code(), ClientIp.of(request));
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
