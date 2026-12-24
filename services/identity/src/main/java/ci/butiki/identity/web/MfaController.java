package ci.butiki.identity.web;

import ci.butiki.identity.mfa.Caller;
import ci.butiki.identity.mfa.MfaService;
import ci.butiki.identity.mfa.MfaService.RecoveryCodeBatch;
import ci.butiki.identity.mfa.MfaService.Setup;
import ci.butiki.identity.mfa.MfaService.Status;
import ci.butiki.identity.session.SessionRejectedException;
import ci.butiki.identity.session.SessionService;
import ci.butiki.identity.session.SessionService.Proof;
import ci.butiki.identity.token.AccessTokens;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Validation en deux étapes du compte connecté. Les écritures exigent une connexion de moins de 10 minutes (403
 * {@code auth.reauthentication-required}) ; les réponses qui portent un secret ou des codes ne sont jamais mises en
 * cache.
 */
@RestController
@RequestMapping("/auth/2fa")
@Tag(name = "Validation en deux étapes")
class MfaController {

    record StatusResponse(boolean enabled, Instant confirmedAt, int recoveryCodesRemaining) {}

    record SetupResponse(String secret, String otpauthUri, long expiresInSeconds) {

        @Override
        public String toString() {
            return "SetupResponse[expiresInSeconds=" + expiresInSeconds + "]";
        }
    }

    record CodeRequest(@NotBlank @Size(max = 32) String code) {}

    record RecoveryCodesResponse(List<String> recoveryCodes) {

        @Override
        public String toString() {
            return "RecoveryCodesResponse[count=" + recoveryCodes.size() + "]";
        }
    }

    record VerifyRequest(
            @Size(max = 32) String code, @Size(max = 32) String recoveryCode) {}

    record Verified(UUID accountId, long expiresInSeconds, int recoveryCodesRemaining) {}

    record DisableRequest(
            @Size(max = 32) String code, @Size(max = 32) String recoveryCode) {}

    private final MfaService mfa;
    private final SessionService sessions;
    private final SessionCookies cookies;
    private final Clock clock;

    MfaController(MfaService mfa, SessionService sessions, SessionCookies cookies, Clock clock) {
        this.mfa = mfa;
        this.sessions = sessions;
        this.cookies = cookies;
        this.clock = clock;
    }

    @PostMapping("/verify")
    @Operation(
            summary = "Saisir le code de validation en deux étapes",
            description = "Avec le cookie butiki_refresh et un code de l'application (code) ou de secours"
                    + " (recoveryCode). Élève la session restreinte ouverte par le premier facteur, ou, sur une"
                    + " session déjà complète, remet à jour sa dernière authentification (auth_time). Pose de"
                    + " nouveaux cookies. 5 codes faux bloquent le compte 15 minutes, puis de plus en plus longtemps.")
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "mfa.invalid-code (remainingAttempts)")
    @ApiResponse(
            responseCode = "401",
            description = "session.missing, session.invalid, session.superseded, session.reused")
    @ApiResponse(responseCode = "409", description = "mfa.not-enabled")
    @ApiResponse(responseCode = "429", description = "mfa.locked (Retry-After)")
    ResponseEntity<Verified> verify(
            @Valid @RequestBody VerifyRequest body,
            @Parameter(hidden = true) @CookieValue(name = SessionCookies.REFRESH, required = false) String refreshToken,
            HttpServletRequest request) {
        var elevated = sessions.elevate(refreshToken, (accountId, sessionId, stepUp) -> {
            var caller = new Caller(
                    accountId, sessionId, null, ClientIp.of(request), request.getHeader(HttpHeaders.USER_AGENT));
            var verification = mfa.verify(caller, body.code(), body.recoveryCode(), stepUp);
            return new Proof(verification.factor(), verification.recoveryCodesRemaining());
        });
        var headers = new HttpHeaders();
        cookies.write(headers, elevated.tokens());
        long expiresIn = Duration.between(
                        clock.instant(), elevated.tokens().accessToken().expiresAt())
                .toSeconds();
        return ResponseEntity.ok()
                .headers(headers)
                .cacheControl(CacheControl.noStore())
                .body(new Verified(
                        elevated.tokens().accountId(),
                        expiresIn,
                        elevated.proof().recoveryCodesRemaining()));
    }

    @GetMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "État de la validation en deux étapes du compte")
    StatusResponse status(@AuthenticationPrincipal Jwt jwt) {
        requireVerified(jwt);
        Status status = mfa.status(UUID.fromString(jwt.getSubject()));
        return new StatusResponse(status.enabled(), status.confirmedAt(), status.recoveryCodesRemaining());
    }

    @PostMapping("/setup")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            summary = "Commencer l'activation",
            description =
                    "Renvoie le secret et l'adresse otpauth:// à enregistrer dans l'application d'authentification."
                            + " Valable 10 minutes ; un nouvel appel remplace le secret non confirmé.")
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "auth.reauthentication-required ou mfa.required")
    @ApiResponse(responseCode = "409", description = "mfa.already-enabled")
    ResponseEntity<SetupResponse> setup(@AuthenticationPrincipal Jwt jwt, HttpServletRequest request) {
        requireVerified(jwt);
        Setup setup = mfa.setup(caller(jwt, request));
        return noStore(new SetupResponse(setup.secret(), setup.otpauthUri(), setup.expiresInSeconds()));
    }

    @PostMapping("/setup/confirm")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            summary = "Confirmer l'activation avec un premier code",
            description = "Renvoie les 10 codes de secours, affichés une seule fois.")
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "mfa.invalid-code (remainingAttempts)")
    @ApiResponse(responseCode = "403", description = "auth.reauthentication-required ou mfa.required")
    @ApiResponse(responseCode = "409", description = "mfa.already-enabled ou mfa.setup-expired")
    @ApiResponse(responseCode = "429", description = "mfa.locked (Retry-After)")
    ResponseEntity<RecoveryCodesResponse> confirm(
            @Valid @RequestBody CodeRequest body,
            @Parameter(hidden = true) @CookieValue(name = SessionCookies.REFRESH, required = false) String refreshToken,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest request) {
        requireVerified(jwt);
        var codes = codes(mfa.confirm(caller(jwt, request), body.code()));
        // La session qui active devient une session complète : de nouveaux jetons portent amr [..., otp, mfa].
        var headers = new HttpHeaders();
        if (refreshToken != null) {
            try {
                var elevated = sessions.elevate(refreshToken, (accountId, sessionId, stepUp) -> new Proof("otp", 0));
                cookies.write(headers, elevated.tokens());
            } catch (SessionRejectedException e) {
                // L'activation est faite et les codes doivent être montrés : cette session sera restreinte à son
                // prochain renouvellement, et le code la rétablira.
            }
        }
        return ResponseEntity.ok()
                .headers(headers)
                .cacheControl(CacheControl.noStore())
                .body(codes);
    }

    @PostMapping("/recovery-codes")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            summary = "Renouveler les codes de secours",
            description = "Exige un code de l'application. Les anciens codes cessent de valoir immédiatement.")
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "mfa.invalid-code (remainingAttempts)")
    @ApiResponse(responseCode = "403", description = "auth.reauthentication-required ou mfa.required")
    @ApiResponse(responseCode = "409", description = "mfa.not-enabled")
    @ApiResponse(responseCode = "429", description = "mfa.locked (Retry-After)")
    ResponseEntity<RecoveryCodesResponse> regenerate(
            @Valid @RequestBody CodeRequest body, @AuthenticationPrincipal Jwt jwt, HttpServletRequest request) {
        requireVerified(jwt);
        return noStore(codes(mfa.regenerateRecoveryCodes(caller(jwt, request), body.code())));
    }

    @PostMapping("/disable")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            summary = "Désactiver la validation en deux étapes",
            description =
                    "Avec un code de l'application (code) ou un code de secours (recoveryCode)," + " pas les deux.")
    @ApiResponse(responseCode = "400", description = "mfa.invalid-code (remainingAttempts)")
    @ApiResponse(responseCode = "403", description = "auth.reauthentication-required ou mfa.required")
    @ApiResponse(responseCode = "409", description = "mfa.not-enabled")
    @ApiResponse(responseCode = "429", description = "mfa.locked (Retry-After)")
    void disable(
            @Valid @RequestBody DisableRequest body, @AuthenticationPrincipal Jwt jwt, HttpServletRequest request) {
        requireVerified(jwt);
        mfa.disable(caller(jwt, request), body.code(), body.recoveryCode());
    }

    /** 403 mfa.required : une session restreinte ne touche pas aux réglages de sécurité du compte. */
    private void requireVerified(Jwt jwt) {
        mfa.requireVerified(UUID.fromString(jwt.getSubject()), jwt.getClaimAsStringList(AccessTokens.AMR));
    }

    private static Caller caller(Jwt jwt, HttpServletRequest request) {
        String sid = jwt.getClaimAsString(AccessTokens.SESSION_ID);
        return new Caller(
                UUID.fromString(jwt.getSubject()),
                sid == null ? null : UUID.fromString(sid),
                jwt.getClaimAsInstant(AccessTokens.AUTH_TIME),
                ClientIp.of(request),
                request.getHeader(HttpHeaders.USER_AGENT));
    }

    private static RecoveryCodesResponse codes(RecoveryCodeBatch batch) {
        return new RecoveryCodesResponse(batch.codes());
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
