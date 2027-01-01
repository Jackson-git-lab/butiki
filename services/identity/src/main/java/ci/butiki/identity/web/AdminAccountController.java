package ci.butiki.identity.web;

import ci.butiki.identity.account.AccountStatus;
import ci.butiki.identity.account.Role;
import ci.butiki.identity.admin.AccountSearches;
import ci.butiki.identity.admin.PlatformRoles;
import ci.butiki.identity.admin.RoleAudit;
import ci.butiki.security.RecentAuth;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Gestion des comptes de l'équipe Butiki. Joignable seulement depuis les adresses autorisées de la passerelle ; le
 * service revérifie le rôle et la validation en deux étapes du jeton.
 */
@RestController
@RequestMapping("/admin/accounts")
@Tag(name = "Administration")
class AdminAccountController {

    static final int MAX_PAGE = 100;

    /** {@code role} : SUPPORT ou ADMIN ; {@code null} retire le rôle de plateforme. */
    record PlatformRoleRequest(
            Role role,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "3 à 500 caractères, sans donnée personnelle")
            String reason) {}

    record AccountSearchRequest(
            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Adresse exacte et complète")
            String email) {}

    record FoundAccount(
            @Schema(requiredMode = RequiredMode.REQUIRED) UUID id,
            @Schema(requiredMode = RequiredMode.REQUIRED) String email,
            String displayName,
            @Schema(requiredMode = RequiredMode.REQUIRED) AccountStatus status,

            @Schema(description = "SUPPORT ou ADMIN ; absent sans rôle de plateforme")
            Role role) {}

    record AccountSearchResponse(
            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Vide, ou le seul compte de cette adresse")
            List<FoundAccount> items) {}

    @Schema(name = "AuditEntry")
    record AuditEntry(
            @Schema(requiredMode = RequiredMode.REQUIRED) UUID id,
            @Schema(requiredMode = RequiredMode.REQUIRED) Instant at,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Journal d'origine")
            String source,

            @Schema(requiredMode = RequiredMode.REQUIRED) String action,

            @Schema(description = "Compte auteur") String actor,

            @Schema(description = "Compte visé ; absent si la recherche n'a rien trouvé")
            String target,

            @Schema(description = "Motif saisi") String reason) {}

    @Schema(name = "AuditPage")
    record AuditPage(
            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Du plus récent au plus ancien")
            List<AuditEntry> items,

            @Schema(requiredMode = RequiredMode.REQUIRED) boolean hasMore) {}

    record PlatformRoleResponse(UUID accountId, Role previousRole, Role role, boolean changed) {}

    private final PlatformRoles roles;

    private final AccountSearches searches;
    private final RoleAudit audit;

    AdminAccountController(PlatformRoles roles, AccountSearches searches, RoleAudit audit) {
        this.roles = roles;
        this.searches = searches;
        this.audit = audit;
    }

    @PostMapping("/search")
    @PreAuthorize("@platformAccess.admin()")
    @RecentAuth
    @Operation(
            summary = "Chercher un compte par son adresse e-mail",
            description = "ADMIN seulement, avec une authentification de moins de 10 minutes. Adresse exacte, jamais un"
                    + " début d'adresse. Un POST pour qu'elle ne figure dans aucune adresse ni journal d'accès. Chaque"
                    + " recherche est journalisée, trouvée ou non ; 20 par heure et par administrateur.")
    @ApiResponse(responseCode = "200", description = "Le compte, s'il existe")
    @ApiResponse(responseCode = "400", description = "email.invalid")
    @ApiResponse(responseCode = "403", description = "auth.forbidden, auth.reauthentication-required")
    @ApiResponse(responseCode = "429", description = "admin.search-limit")
    ResponseEntity<AccountSearchResponse> searchAccount(
            @RequestBody AccountSearchRequest body, @AuthenticationPrincipal Jwt jwt, HttpServletRequest request) {
        var found = searches.byEmail(UUID.fromString(jwt.getSubject()), body.email(), ClientIp.of(request));
        return noStore(new AccountSearchResponse(found.stream()
                .map(a -> new FoundAccount(
                        a.id(), a.email(), a.displayName(), a.status(), a.role().orElse(null)))
                .toList()));
    }

    @GetMapping("/audit")
    @PreAuthorize("@platformAccess.admin()")
    @Operation(
            summary = "Journal d'Identité",
            description = "ADMIN seulement. Changements de rôle de plateforme et recherches de comptes. Pour la suite,"
                    + " before et beforeId reprennent la date et l'identifiant de la dernière ligne reçue.")
    @ApiResponse(responseCode = "200", description = "Une page du journal")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    ResponseEntity<AuditPage> readAccountsAudit(
            @RequestParam(required = false) Instant before,
            @RequestParam(required = false) UUID beforeId,
            @RequestParam(defaultValue = "50") int limit) {
        int size = Math.clamp(limit, 1, MAX_PAGE);
        // Une ligne de plus que demandé dit s'il en reste.
        var found = audit.before(before, beforeId, size + 1).stream()
                .map(l -> new AuditEntry(l.id(), l.at(), l.source(), l.action(), l.actor(), l.target(), l.reason()))
                .toList();
        boolean hasMore = found.size() > size;
        return noStore(new AuditPage(hasMore ? found.subList(0, size) : found, hasMore));
    }

    @PutMapping("/{id}/platform-role")
    @PreAuthorize("@platformAccess.admin()")
    @RecentAuth
    @Operation(
            summary = "Changer le rôle de plateforme d'un compte",
            description = "ADMIN seulement, avec une authentification de moins de 10 minutes. Jamais sur son propre"
                    + " compte, jamais en retirant le dernier ADMIN, avec un motif de 3 à 500 caractères. Chaque"
                    + " changement est journalisé (qui, quel compte, ancien et nouveau rôle, motif, empreinte de"
                    + " l'adresse). Les jetons déjà émis gardent leur"
                    + " ancien rôle au plus 5 minutes.")
    @ApiResponse(responseCode = "200", description = "Le rôle après le changement")
    @ApiResponse(responseCode = "400", description = "role.invalid, role.reason-invalid")
    @ApiResponse(
            responseCode = "403",
            description = "auth.forbidden, auth.reauthentication-required, admin.self-change")
    @ApiResponse(responseCode = "404", description = "account.not-found")
    @ApiResponse(responseCode = "409", description = "admin.last-admin, account.not-active")
    ResponseEntity<PlatformRoleResponse> change(
            @PathVariable UUID id,
            @RequestBody PlatformRoleRequest body,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest request) {
        var result =
                roles.change(UUID.fromString(jwt.getSubject()), id, body.role(), body.reason(), ClientIp.of(request));
        return noStore(new PlatformRoleResponse(
                result.accountId(),
                result.previousRole().orElse(null),
                result.role().orElse(null),
                result.changed()));
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
