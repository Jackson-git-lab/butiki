package ci.butiki.commerce.shop;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Résolution d'un domaine personnalisé par la vitrine, sans connexion. */
@RestController
@Tag(name = "Vitrine")
class PublicDomainController {

    private final CustomDomains domains;
    private final PublicShops shops;

    PublicDomainController(CustomDomains domains, PublicShops shops) {
        this.domains = domains;
        this.shops = shops;
    }

    @GetMapping("/public/domains/{host}")
    @Operation(summary = "Boutique d'un domaine", description = "Sans connexion. Domaines prouvés seulement.")
    @ApiResponse(responseCode = "200", description = "La boutique du domaine")
    @ApiResponse(responseCode = "404", description = "Aucune boutique ne sert ce domaine")
    ResponseEntity<PublicDomainResponse> publicDomain(@PathVariable String host) {
        return domains.shopServing(host)
                .flatMap(this::answer)
                .map(body -> ResponseEntity.ok()
                        .cacheControl(
                                CacheControl.maxAge(Duration.ofSeconds(60)).cachePublic())
                        .body(body))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private Optional<PublicDomainResponse> answer(UUID shopId) {
        return shops.slugOf(shopId)
                .map(slug -> new PublicDomainResponse(
                        slug, domains.primaryHost(shopId).orElse(null)));
    }
}
