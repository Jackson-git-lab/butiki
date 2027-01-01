package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.security.RecentAuth;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Domaines personnalisés, au propriétaire ; chaque écriture demande une authentification récente. */
@RestController
@Tag(name = "Domaines")
class CustomDomainController {

    private final CustomDomains domains;
    private final DomainCheckLimiter limiter;

    CustomDomainController(CustomDomains domains, DomainCheckLimiter limiter) {
        this.domains = domains;
        this.limiter = limiter;
    }

    @GetMapping("/shops/{shopId}/domains")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(summary = "Domaines personnalisés", description = "Saisis, à pointer et servis.")
    @ApiResponse(responseCode = "200", description = "Les domaines de la boutique")
    DomainsResponse listDomains(@PathVariable UUID shopId) {
        return domains.overview(ShopContext.require());
    }

    @PostMapping("/shops/{shopId}/domains")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @RecentAuth
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "Ajouter un domaine",
            description = "Deux au plus (www et domaine nu). Offres Pro et Business. Le domaine n'est servi qu'après"
                    + " contrôle de ses enregistrements DNS.")
    @ApiResponse(responseCode = "201", description = "Domaine saisi, à pointer")
    @ApiResponse(responseCode = "400", description = "domain.invalid")
    @ApiResponse(responseCode = "403", description = "plan.feature-unavailable, auth.reauthentication-required")
    @ApiResponse(responseCode = "409", description = "domain.already-added, domain.limit-reached ou shop.closed")
    DomainsResponse addDomain(@PathVariable UUID shopId, @RequestBody AddDomainRequest body) {
        UUID id = ShopContext.require();
        domains.add(id, body.host());
        return domains.overview(id);
    }

    @PostMapping("/shops/{shopId}/domains/{domainId}/check")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @RecentAuth
    @Operation(
            summary = "Contrôler un domaine",
            description = "Interroge le DNS maintenant ; le contrôle a aussi lieu chaque jour. 10 demandes par heure.")
    @ApiResponse(responseCode = "200", description = "Les domaines, avec le résultat")
    @ApiResponse(responseCode = "403", description = "plan.feature-unavailable, auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "domain.unknown")
    @ApiResponse(responseCode = "429", description = "domain.check-too-often")
    DomainsResponse checkDomain(@PathVariable UUID shopId, @PathVariable UUID domainId) {
        UUID id = ShopContext.require();
        limiter.acquire(id).ifPresent(retry -> {
            throw CustomDomainRejectedException.tooManyChecks(retry);
        });
        domains.verify(id, domainId);
        return domains.overview(id);
    }

    @PutMapping("/shops/{shopId}/domains/{domainId}/primary")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @RecentAuth
    @Operation(
            summary = "Choisir le domaine principal",
            description = "L'autre domaine renvoie vers lui. Le sous-domaine reste ouvert.")
    @ApiResponse(responseCode = "200", description = "Les domaines")
    @ApiResponse(responseCode = "403", description = "plan.feature-unavailable, auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "domain.unknown")
    @ApiResponse(responseCode = "409", description = "domain.not-active ou shop.closed")
    DomainsResponse setPrimaryDomain(@PathVariable UUID shopId, @PathVariable UUID domainId) {
        UUID id = ShopContext.require();
        domains.makePrimary(id, domainId);
        return domains.overview(id);
    }

    @DeleteMapping("/shops/{shopId}/domains/{domainId}")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @RecentAuth
    @Operation(summary = "Retirer un domaine")
    @ApiResponse(responseCode = "200", description = "Les domaines restants")
    @ApiResponse(responseCode = "403", description = "auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "domain.unknown")
    DomainsResponse removeDomain(@PathVariable UUID shopId, @PathVariable UUID domainId) {
        UUID id = ShopContext.require();
        domains.remove(id, domainId);
        return domains.overview(id);
    }
}
