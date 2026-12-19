package ci.butiki.identity.web;

import ci.butiki.identity.mfa.Caller;
import ci.butiki.identity.mfa.MfaService;
import ci.butiki.identity.mfa.MfaService.RecoveryCodeBatch;
import ci.butiki.identity.mfa.MfaService.Setup;
import ci.butiki.identity.mfa.MfaService.Status;
import ci.butiki.identity.token.AccessTokens;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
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

    record DisableRequest(
            @Size(max = 32) String code, @Size(max = 32) String recoveryCode) {}

    private final MfaService mfa;

    MfaController(MfaService mfa) {
        this.mfa = mfa;
    }

    @GetMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "État de la validation en deux étapes du compte")
    StatusResponse status(@AuthenticationPrincipal Jwt jwt) {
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
    @ApiResponse(responseCode = "403", description = "auth.reauthentication-required")
    @ApiResponse(responseCode = "409", description = "mfa.already-enabled")
    ResponseEntity<SetupResponse> setup(@AuthenticationPrincipal Jwt jwt, HttpServletRequest request) {
        Setup setup = mfa.setup(caller(jwt, request));
        return noStore(new SetupResponse(setup.secret(), setup.otpauthUri(), setup.expiresInSeconds()));
    }

    @PostMapping("/setup/confirm")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            summary = "Confirmer l'activation avec un premier code",
            description = "Renvoie les 10 codes de secours, affichés une seule fois.")
    @ApiResponse(responseCode = "400", description = "mfa.invalid-code (remainingAttempts)")
    @ApiResponse(responseCode = "403", description = "auth.reauthentication-required")
    @ApiResponse(responseCode = "409", description = "mfa.already-enabled ou mfa.setup-expired")
    @ApiResponse(responseCode = "429", description = "mfa.locked (Retry-After)")
    ResponseEntity<RecoveryCodesResponse> confirm(
            @Valid @RequestBody CodeRequest body, @AuthenticationPrincipal Jwt jwt, HttpServletRequest request) {
        return noStore(codes(mfa.confirm(caller(jwt, request), body.code())));
    }

    @PostMapping("/recovery-codes")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            summary = "Renouveler les codes de secours",
            description = "Exige un code de l'application. Les anciens codes cessent de valoir immédiatement.")
    @ApiResponse(responseCode = "400", description = "mfa.invalid-code (remainingAttempts)")
    @ApiResponse(responseCode = "403", description = "auth.reauthentication-required")
    @ApiResponse(responseCode = "409", description = "mfa.not-enabled")
    @ApiResponse(responseCode = "429", description = "mfa.locked (Retry-After)")
    ResponseEntity<RecoveryCodesResponse> regenerate(
            @Valid @RequestBody CodeRequest body, @AuthenticationPrincipal Jwt jwt, HttpServletRequest request) {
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
    @ApiResponse(responseCode = "403", description = "auth.reauthentication-required")
    @ApiResponse(responseCode = "409", description = "mfa.not-enabled")
    @ApiResponse(responseCode = "429", description = "mfa.locked (Retry-After)")
    void disable(
            @Valid @RequestBody DisableRequest body, @AuthenticationPrincipal Jwt jwt, HttpServletRequest request) {
        mfa.disable(caller(jwt, request), body.code(), body.recoveryCode());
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
