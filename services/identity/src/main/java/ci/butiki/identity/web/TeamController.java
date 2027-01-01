package ci.butiki.identity.web;

import ci.butiki.identity.account.StaffProfile;
import ci.butiki.identity.team.Invitations;
import ci.butiki.identity.team.Team;
import ci.butiki.security.RecentAuth;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Équipe d'une boutique, réservée à son propriétaire. L'invitation entre par Commerce, qui connaît l'offre ; le reste
 * vient ici directement : on peut retirer un employé même sans offre.
 */
@RestController
@RequestMapping("/shops/{shopId}/team")
@PreAuthorize("@shopAccess.owns(#shopId)")
@Tag(name = "Équipe")
class TeamController {

    record ProfileChange(@NotNull StaffProfile profile) {}

    /** @param immediate faux : les droits précédents restent au plus jusqu'à l'expiration du jeton, 5 minutes */
    @Schema(name = "TeamChange")
    record Change(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean immediate) {}

    private final Team team;
    private final Invitations invitations;

    TeamController(Team team, Invitations invitations) {
        this.team = team;
        this.invitations = invitations;
    }

    @GetMapping
    @Operation(operationId = "team", summary = "Employés et invitations en attente")
    @ApiResponse(responseCode = "200", description = "L'équipe", useReturnTypeSchema = true)
    ResponseEntity<Team.View> team(@PathVariable UUID shopId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(team.of(shopId));
    }

    @PostMapping("/invitations/{invitationId}/resend")
    @RecentAuth
    @Operation(
            operationId = "resendInvitation",
            summary = "Renvoyer une invitation",
            description = "Nouveau lien, l'ancien ne vaut plus rien. Après 60 secondes, 3 fois au plus."
                    + " Authentification de moins de 10 minutes.")
    @ApiResponse(responseCode = "200", description = "Le nouveau lien", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "auth.forbidden ou auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "invitation.unknown")
    @ApiResponse(responseCode = "429", description = "team.resend-too-soon, team.resend-limit ou team.too-many")
    ResponseEntity<Invitations.Sent> resend(
            @PathVariable UUID shopId, @PathVariable UUID invitationId, @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(invitations.resend(shopId, account(jwt), invitationId));
    }

    @DeleteMapping("/invitations/{invitationId}")
    @Operation(operationId = "cancelInvitation", summary = "Annuler une invitation")
    @ApiResponse(responseCode = "204", description = "Annulée")
    @ApiResponse(responseCode = "404", description = "invitation.unknown")
    ResponseEntity<Void> cancel(
            @PathVariable UUID shopId, @PathVariable UUID invitationId, @AuthenticationPrincipal Jwt jwt) {
        invitations.cancel(shopId, account(jwt), invitationId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/members/{accountId}")
    @RecentAuth
    @Operation(
            operationId = "changeMemberProfile",
            summary = "Changer le profil d'un employé",
            description = "Authentification de moins de 10 minutes.")
    @ApiResponse(responseCode = "200", description = "Changé", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "auth.forbidden ou auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "team.unknown-member")
    @ApiResponse(responseCode = "409", description = "team.owner")
    Change changeProfile(
            @PathVariable UUID shopId,
            @PathVariable UUID accountId,
            @Valid @RequestBody ProfileChange body,
            @AuthenticationPrincipal Jwt jwt) {
        return new Change(team.changeProfile(shopId, account(jwt), accountId, body.profile()));
    }

    @DeleteMapping("/members/{accountId}")
    @RecentAuth
    @Operation(
            operationId = "removeMember",
            summary = "Retirer un employé",
            description = "Rejouable. Ses sessions restent ouvertes. Authentification de moins de 10 minutes.")
    @ApiResponse(responseCode = "200", description = "Retiré", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "auth.forbidden ou auth.reauthentication-required")
    @ApiResponse(responseCode = "409", description = "team.owner")
    Change remove(@PathVariable UUID shopId, @PathVariable UUID accountId, @AuthenticationPrincipal Jwt jwt) {
        return new Change(team.remove(shopId, account(jwt), accountId));
    }

    private static UUID account(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
