package ci.butiki.commerce.shop;

import io.swagger.v3.oas.annotations.Hidden;
import java.util.Locale;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Question posée par Caddy avant de demander un certificat (option {@code ask}) : 200 pour accepter, 404 pour
 * refuser. Seuls sont acceptés les sous-domaines des boutiques publiées et leurs domaines personnalisés prouvés, tant
 * que l'offre les comprend ; les noms de la plateforme sont réglés dans le Caddyfile.
 * Chemin interne, que la passerelle ne route pas. Caddy ne peut pas y joindre de secret ; la réponse ne dit rien de
 * plus que la vitrine publique.
 */
@Hidden
@RestController
class CertificateController {

    private final PublicShops shops;
    private final String rootDomain;

    private final CustomDomains domains;

    CertificateController(PublicShops shops, CustomDomains domains, ShopProperties properties) {
        this.shops = shops;
        this.domains = domains;
        this.rootDomain = properties.rootDomain().toLowerCase(Locale.ROOT);
    }

    @GetMapping("/internal/certificates")
    ResponseEntity<Void> allow(@RequestParam String domain) {
        return allowed(domain.toLowerCase(Locale.ROOT))
                ? ResponseEntity.ok().build()
                : ResponseEntity.notFound().build();
    }

    private boolean allowed(String domain) {
        String suffix = "." + rootDomain;
        if (!domain.endsWith(suffix)) {
            return domains.shopServing(domain)
                    .filter(shopId -> domains.entitledShop(shopId) && shops.isPublished(shopId))
                    .isPresent();
        }
        String label = domain.substring(0, domain.length() - suffix.length());
        // Un nom mal formé (dont tout sous-domaine à plusieurs niveaux) est refusé sans lire la base.
        return Slugs.check(label).filter(Slugs.Problem.INVALID::equals).isEmpty() && shops.isPublished(label);
    }
}
