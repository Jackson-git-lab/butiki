package ci.butiki.identity.web;

import ci.butiki.identity.account.Role;
import ci.butiki.identity.admin.PlatformRoles;
import ci.butiki.security.RecentAuth;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Gestion des comptes de l'équipe Butiki. Joignable seulement depuis les adresses autorisées de la passerelle ; le
 * service revérifie le rôle et la validation en deux étapes du jeton.
 */
@RestController
@RequestMapping("/admin/accounts")
@Tag(name = "Administration")
class AdminAccountController {

    /** {@code role} : SUPPORT ou ADMIN ; {@code null} retire le rôle de plateforme. */
    record PlatformRoleRequest(Role role) {}

    record PlatformRoleResponse(UUID accountId, Role previousRole, Role role, boolean changed) {}

    private final PlatformRoles roles;

    AdminAccountController(PlatformRoles roles) {
        this.roles = roles;
    }

    @PutMapping("/{id}/platform-role")
    @PreAuthorize("@platformAccess.admin()")
    @RecentAuth
    @Operation(
            summary = "Changer le rôle de plateforme d'un compte",
            description = "ADMIN seulement, avec une authentification de moins de 10 minutes. Jamais sur son propre"
                    + " compte, jamais en retirant le dernier ADMIN. Chaque changement est journalisé (qui, quel"
                    + " compte, ancien et nouveau rôle, empreinte de l'adresse). Les jetons déjà émis gardent leur"
                    + " ancien rôle au plus 5 minutes.")
    @ApiResponse(responseCode = "400", description = "role.invalid")
    @ApiResponse(
            responseCode = "403",
            description = "auth.forbidden, auth.reauthentication-required, admin.self-change")
    @ApiResponse(responseCode = "404", description = "account.not-found")
    @ApiResponse(responseCode = "409", description = "admin.last-admin")
    ResponseEntity<PlatformRoleResponse> change(
            @PathVariable UUID id,
            @RequestBody PlatformRoleRequest body,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest request) {
        var result = roles.change(UUID.fromString(jwt.getSubject()), id, body.role(), ClientIp.of(request));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new PlatformRoleResponse(
                        result.accountId(),
                        result.previousRole().orElse(null),
                        result.role().orElse(null),
                        result.changed()));
    }
}
