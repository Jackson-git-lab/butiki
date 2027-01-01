package ci.butiki.identity.web;

import ci.butiki.identity.mfa.Caller;
import ci.butiki.identity.mfa.MfaService;
import ci.butiki.identity.session.Session;
import ci.butiki.identity.session.SessionService;
import ci.butiki.identity.token.AccessTokens;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Appareils connectés du compte. Fermer un accès n'exige pas d'authentification récente, pour rester rapide ; une
 * session restreinte est refusée (403 {@code mfa.required}).
 */
@RestController
@RequestMapping("/me/sessions")
@Tag(name = "Session")
class MeSessionsController {

    @Schema(name = "ConnectedDevice")
    record Device(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "La session de cette demande")
            boolean current,

            @Schema(description = "En-tête User-Agent à la connexion ; absent s'il n'était pas donné")
            String userAgent,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant createdAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant lastUsedAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<String> methods) {}

    private final SessionService sessions;
    private final MfaService mfa;

    MeSessionsController(SessionService sessions, MfaService mfa) {
        this.sessions = sessions;
        this.mfa = mfa;
    }

    @GetMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            operationId = "listSessions",
            summary = "Appareils connectés",
            description =
                    "Sessions ni fermées ni expirées, la dernière utilisée d'abord. Ni ville ni adresse : elles ne"
                            + " sont pas conservées.")
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "mfa.required")
    ResponseEntity<List<Device>> list(@AuthenticationPrincipal Jwt jwt) {
        requireVerified(jwt);
        UUID current = sessionId(jwt);
        List<Device> devices = sessions.devices(UUID.fromString(jwt.getSubject())).stream()
                .map(session -> device(session, current))
                .toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(devices);
    }

    @DeleteMapping("/{sessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(operationId = "closeSession", summary = "Déconnecter un appareil")
    @ApiResponse(responseCode = "204", description = "Déconnecté")
    @ApiResponse(responseCode = "403", description = "mfa.required")
    @ApiResponse(responseCode = "404", description = "session.unknown")
    @ApiResponse(responseCode = "409", description = "session.current")
    void close(@PathVariable UUID sessionId, @AuthenticationPrincipal Jwt jwt, HttpServletRequest request) {
        requireVerified(jwt);
        sessions.closeDevice(caller(jwt, request), sessionId);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(operationId = "closeOtherSessions", summary = "Déconnecter tous les autres appareils")
    @ApiResponse(responseCode = "204", description = "Déconnectés")
    @ApiResponse(responseCode = "403", description = "mfa.required")
    void closeOthers(@AuthenticationPrincipal Jwt jwt, HttpServletRequest request) {
        requireVerified(jwt);
        sessions.closeOtherDevices(caller(jwt, request));
    }

    private void requireVerified(Jwt jwt) {
        mfa.requireVerified(UUID.fromString(jwt.getSubject()), jwt.getClaimAsStringList(AccessTokens.AMR));
    }

    private static Device device(Session session, UUID current) {
        return new Device(
                session.id(),
                session.id().equals(current),
                session.userAgent(),
                session.createdAt(),
                session.lastUsedAt(),
                session.amr());
    }

    private static UUID sessionId(Jwt jwt) {
        String sid = jwt.getClaimAsString(AccessTokens.SESSION_ID);
        return sid == null ? null : UUID.fromString(sid);
    }

    private static Caller caller(Jwt jwt, HttpServletRequest request) {
        return new Caller(
                UUID.fromString(jwt.getSubject()),
                sessionId(jwt),
                jwt.getClaimAsInstant(AccessTokens.AUTH_TIME),
                ClientIp.of(request),
                request.getHeader(HttpHeaders.USER_AGENT));
    }
}
