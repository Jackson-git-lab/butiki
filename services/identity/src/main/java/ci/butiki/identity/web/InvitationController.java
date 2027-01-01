package ci.butiki.identity.web;

import ci.butiki.identity.mfa.MfaService;
import ci.butiki.identity.team.Invitations;
import ci.butiki.identity.team.Team;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Côté invité : lire un lien, l'accepter, quitter une boutique. Le jeton voyage dans le corps, jamais dans l'adresse. */
@RestController
@Tag(name = "Équipe")
class InvitationController {

    record InvitationToken(@NotBlank @Size(max = 100) String token) {}

    @Schema(name = "InvitationAccepted")
    record Accepted(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID shopId) {}

    private final Invitations invitations;
    private final Team team;
    private final MfaService mfa;

    InvitationController(Invitations invitations, Team team, MfaService mfa) {
        this.invitations = invitations;
        this.team = team;
        this.mfa = mfa;
    }

    @PostMapping("/auth/invitations/preview")
    @Operation(
            operationId = "previewInvitation",
            summary = "Lire une invitation",
            description =
                    "Public, limité par adresse IP. Même réponse pour un lien inconnu, expiré, annulé ou utilisé.")
    @ApiResponse(responseCode = "200", description = "L'invitation", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "invitation.unknown")
    @ApiResponse(responseCode = "429", description = "team.too-many")
    ResponseEntity<Invitations.Preview> preview(@Valid @RequestBody InvitationToken body, HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(invitations.preview(body.token(), ClientIp.of(request)));
    }

    @PostMapping("/me/invitations/accept")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            operationId = "acceptInvitation",
            summary = "Accepter une invitation",
            description = "Le compte doit avoir vérifié l'adresse ou le numéro invité, et saisi son second facteur s'il"
                    + " est actif. POST /auth/shop passe ensuite sur la boutique.")
    @ApiResponse(responseCode = "200", description = "Boutique rejointe", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "invitation.wrong-account, mfa.required ou account.suspended")
    @ApiResponse(responseCode = "404", description = "invitation.unknown")
    @ApiResponse(responseCode = "409", description = "team.already-member")
    @ApiResponse(responseCode = "429", description = "team.too-many")
    Accepted accept(@Valid @RequestBody InvitationToken body, @AuthenticationPrincipal Jwt jwt) {
        UUID accountId = UUID.fromString(jwt.getSubject());
        mfa.requireVerified(accountId, jwt.getClaimAsStringList("amr"));
        return new Accepted(invitations.accept(accountId, body.token()));
    }

    @DeleteMapping("/me/shops/{shopId}")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(operationId = "leaveShop", summary = "Quitter une boutique où l'on est employé")
    @ApiResponse(responseCode = "200", description = "Quittée", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "team.owner")
    TeamController.Change leave(@PathVariable UUID shopId, @AuthenticationPrincipal Jwt jwt) {
        UUID accountId = UUID.fromString(jwt.getSubject());
        mfa.requireVerified(accountId, jwt.getClaimAsStringList("amr"));
        return new TeamController.Change(team.leave(shopId, accountId));
    }
}
