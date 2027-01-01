package ci.butiki.identity.web;

import ci.butiki.identity.account.StaffProfile;
import ci.butiki.identity.team.Invitations;
import ci.butiki.security.RecentAuth;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Invitation demandée par Commerce, qui a vérifié que l'offre comprend une équipe et donne son plafond. Comme
 * {@link InternalShopController} : secret entre services et jeton du propriétaire, jamais depuis le navigateur.
 */
@RestController
@Hidden
class InternalTeamController {

    record Invite(
            @Size(max = 254) String email,
            @Size(max = 32) String phone,
            @NotBlank @Size(max = 200) String displayName,
            StaffProfile profile,
            @NotBlank @Size(max = 200) String shopName,
            @PositiveOrZero Integer maxStaff) {}

    private final Invitations invitations;
    private final byte[] internalToken;

    InternalTeamController(Invitations invitations, @Value("${butiki.internal.token}") String internalToken) {
        this.invitations = invitations;
        this.internalToken = internalToken.getBytes(StandardCharsets.UTF_8);
    }

    @PostMapping("/internal/shops/{shopId}/team-invitations")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @RecentAuth
    ResponseEntity<Invitations.Sent> invite(
            @PathVariable UUID shopId,
            @RequestHeader(name = InternalShopController.TOKEN_HEADER, required = false) String token,
            @Valid @RequestBody Invite body,
            @AuthenticationPrincipal Jwt jwt) {
        // Comparaison en temps constant : la durée de la réponse ne dit rien du secret.
        if (token == null || !MessageDigest.isEqual(internalToken, token.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        Invitations.Sent sent = invitations.invite(
                shopId,
                UUID.fromString(jwt.getSubject()),
                body.email(),
                body.phone(),
                body.displayName(),
                body.profile() == null ? StaffProfile.SELLER : body.profile(),
                body.shopName(),
                body.maxStaff());
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(sent);
    }
}
