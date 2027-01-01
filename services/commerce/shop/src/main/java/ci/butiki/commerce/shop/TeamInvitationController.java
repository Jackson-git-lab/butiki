package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.PlanLimits;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.TeamNotInPlanException;
import ci.butiki.security.RecentAuth;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Invitation d'un employé. Commerce connaît l'offre et son plafond, Identité les membres : la demande entre ici, puis
 * part chez Identité, hors de toute transaction.
 */
@RestController
@Tag(name = "Équipe")
class TeamInvitationController {

    @Schema(name = "TeamInvitationRequest")
    record Request(
            String email,
            String phone,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String displayName,

            @Schema(allowableValues = {"SELLER", "ORDER_PREPARER", "MANAGER"})
            String profile) {}

    @Schema(name = "TeamInvitationSent")
    record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID invitationId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String link,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant expiresAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean emailed) {}

    private final ShopReads reads;
    private final PlanLimits plans;
    private final IdentityTeam identity;

    TeamInvitationController(ShopReads reads, PlanLimits plans, IdentityTeam identity) {
        this.reads = reads;
        this.plans = plans;
        this.identity = identity;
    }

    @PostMapping("/shops/{shopId}/team-invitations")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @RecentAuth
    @Operation(
            operationId = "inviteMember",
            summary = "Inviter un employé",
            description = "Par e-mail ou par téléphone. Le lien n'est rendu qu'ici et au renvoi. Réservé au"
                    + " propriétaire, avec une authentification de moins de 10 minutes.")
    @ApiResponse(responseCode = "201", description = "Invitation créée", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "team.contact-invalid ou team.name-invalid")
    @ApiResponse(
            responseCode = "403",
            description = "auth.forbidden, auth.reauthentication-required ou team.not-in-plan")
    @ApiResponse(responseCode = "409", description = "team.limit-reached, team.already-invited ou team.already-member")
    @ApiResponse(responseCode = "429", description = "team.too-many")
    @ApiResponse(responseCode = "503", description = "team.unavailable")
    ResponseEntity<Response> invite(@PathVariable UUID shopId, @RequestBody Request body) {
        UUID shop = ShopContext.require();
        PlanLimits.Limits limits =
                plans.forShop(shop).filter(l -> l.has(PlanLimits.TEAM)).orElseThrow(TeamNotInPlanException::new);
        ShopResponse current = reads.get(shop);
        if (current == null) {
            return ResponseEntity.notFound().build();
        }
        if (current.status() == ShopStatus.CLOSED) {
            throw new ShopRejectedException(ShopRejectedException.Reason.CLOSED);
        }
        IdentityTeam.Sent sent = identity.invite(
                shop,
                new IdentityTeam.Invite(
                        body.email(),
                        body.phone(),
                        body.displayName(),
                        body.profile(),
                        current.name(),
                        limits.maxStaff()));
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(new Response(sent.invitationId(), sent.link(), sent.expiresAt(), sent.emailed()));
    }
}
