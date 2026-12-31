package ci.butiki.identity.web;

import ci.butiki.identity.mfa.MfaService;
import ci.butiki.identity.privacy.AccountDeletions;
import ci.butiki.security.RecentAuth;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/me/deletion")
@Tag(name = "Données personnelles")
class MeDeletionController {

    @Schema(name = "AccountDeletionScheduled")
    record Scheduled(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant executeAt) {}

    private final AccountDeletions deletions;
    private final MfaService mfa;

    MeDeletionController(AccountDeletions deletions, MfaService mfa) {
        this.deletions = deletions;
        this.mfa = mfa;
    }

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @RecentAuth
    @Operation(
            operationId = "requestDeletion",
            summary = "Demander la suppression de mon compte",
            description = "Exécutée après 7 jours, annulable jusque-là ; le titulaire est prévenu à tous ses contacts."
                    + " Authentification de moins de 10 minutes, avec le second facteur s'il est activé.")
    @ApiResponse(responseCode = "202", description = "Demande enregistrée", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "auth.reauthentication-required ou mfa.required")
    @ApiResponse(responseCode = "409", description = "privacy.platform-role ou privacy.already-requested")
    @ApiResponse(responseCode = "503", description = "privacy.deletion-unavailable")
    ResponseEntity<Scheduled> request(@AuthenticationPrincipal Jwt jwt) {
        UUID accountId = UUID.fromString(jwt.getSubject());
        mfa.requireVerified(accountId, jwt.getClaimAsStringList("amr"));
        return ResponseEntity.accepted().body(new Scheduled(deletions.request(accountId)));
    }

    @GetMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            operationId = "deletionState",
            summary = "État de ma demande de suppression",
            description =
                    "La dernière demande et ses motifs d'attente ou de refus : shop-open, shop-not-purged,"
                            + " orders-in-progress, platform-role. available est faux tant que la suppression n'est pas activée.")
    ResponseEntity<AccountDeletions.State> state(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(deletions.state(UUID.fromString(jwt.getSubject())));
    }

    @DeleteMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(operationId = "cancelDeletion", summary = "Annuler ma demande de suppression")
    @ApiResponse(responseCode = "204", description = "Annulée, ou aucune demande en attente")
    @ApiResponse(responseCode = "409", description = "privacy.deletion-started")
    ResponseEntity<Void> cancel(@AuthenticationPrincipal Jwt jwt) {
        deletions.cancel(UUID.fromString(jwt.getSubject()));
        return ResponseEntity.noContent().build();
    }
}
