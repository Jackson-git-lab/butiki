package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.security.RecentAuth;
import ci.butiki.security.StaffAccess;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Boutique")
class ShopController {

    private final ShopRepository shops;
    private final ShopCreation creation;
    private final ShopSettings settings;
    private final ShopReads reads;

    private final ShopClosures closures;

    ShopController(
            ShopRepository shops,
            ShopCreation creation,
            ShopSettings settings,
            ShopReads reads,
            ShopClosures closures) {
        this.closures = closures;
        this.reads = reads;
        this.shops = shops;
        this.creation = creation;
        this.settings = settings;
    }

    @PostMapping("/shops")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            summary = "Créer une boutique",
            description = "Le compte connecté en devient propriétaire. Le jeton d'accès actuel ne le sait pas encore :"
                    + " le front appelle ensuite /auth/refresh pour obtenir un jeton de cette boutique.")
    @ApiResponse(responseCode = "201", description = "Boutique créée, en brouillon")
    @ApiResponse(
            responseCode = "400",
            description = "shop.incomplete, shop.name-invalid, shop.color-invalid, shop.country-unavailable,"
                    + " slug.invalid ou slug.reserved")
    @ApiResponse(responseCode = "409", description = "slug.taken ou shop.limit-reached")
    ResponseEntity<ShopResponse> create(@RequestBody CreateShopRequest request, @AuthenticationPrincipal Jwt jwt) {
        Shop shop = creation.create(UUID.fromString(jwt.getSubject()), request);
        return ResponseEntity.created(URI.create("/shops/" + shop.getId())).body(ShopResponse.of(shop));
    }

    @GetMapping("/shops/slug-available")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            summary = "L'adresse est-elle libre ?",
            description = "Format, adresses réservées, puis adresses déjà prises. Indicatif : la création revérifie.")
    @ApiResponse(responseCode = "200", description = "Disponibilité de l'adresse")
    SlugAvailability slugAvailable(@RequestParam String slug) {
        return creation.availability(slug);
    }

    @StaffAccess
    @GetMapping("/shops/{shopId}")
    @Operation(summary = "Lire sa boutique", description = "Réservé au propriétaire et aux employés de la boutique.")
    @ApiResponse(responseCode = "200", description = "La boutique")
    @ApiResponse(responseCode = "403", description = "auth.forbidden : le jeton ne donne pas accès à cette boutique")
    ResponseEntity<ShopResponse> get(@PathVariable UUID shopId) {
        // shopId est déjà la boutique courante (vérifiée par ShopRequestInterceptor) : le repository ne voit qu'elle.
        ShopResponse shop = reads.get(ShopContext.require());
        return shop == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(shop);
    }

    @GetMapping("/shops/{shopId}/legal")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(summary = "Informations légales du vendeur", description = "204 tant qu'elles n'ont pas été saisies.")
    @ApiResponse(responseCode = "200", description = "Les informations enregistrées")
    @ApiResponse(responseCode = "204", description = "Pas encore saisies")
    ResponseEntity<SellerLegalInfo> legal(@PathVariable UUID shopId) {
        return shops.findById(ShopContext.require())
                .map(shop -> shop.getLegal()
                        .map(ResponseEntity::ok)
                        .orElseGet(() -> ResponseEntity.noContent().build()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/shops/{shopId}/theme")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(
            summary = "Changer l'apparence",
            description = "Modèle, couleur, logo, bannière, phrase d'accueil, pages À propos et Contact. Remplace"
                    + " toute l'apparence ; la révision augmente et le cache de la vitrine est vidé.")
    @ApiResponse(responseCode = "200", description = "Boutique avec sa nouvelle apparence")
    @ApiResponse(responseCode = "400", description = "theme.invalid, avec la liste des champs dans fields")
    ShopResponse changeTheme(@PathVariable UUID shopId, @RequestBody AppearanceRequest body) {
        return ShopResponse.of(settings.changeAppearance(body));
    }

    @PutMapping("/shops/{shopId}/legal")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(
            summary = "Enregistrer les informations légales",
            description = "Nom, adresse, e-mail et téléphone obligatoires (loi n° 2013-546, art. 5). Réservé au"
                    + " propriétaire.")
    @ApiResponse(responseCode = "200", description = "La boutique, à jour")
    @ApiResponse(responseCode = "400", description = "legal.invalid, avec la liste des champs dans fields")
    ShopResponse changeLegal(@PathVariable UUID shopId, @RequestBody SellerLegalInfo body) {
        return ShopResponse.of(settings.changeLegal(body));
    }

    @PostMapping("/shops/{shopId}/publish")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(
            summary = "Publier la boutique",
            description = "Ouvre la vitrine au public. Sans effet si elle l'est déjà. Réservé au propriétaire.")
    @ApiResponse(responseCode = "200", description = "La boutique, publiée")
    @ApiResponse(
            responseCode = "409",
            description = "shop.legal-incomplete (informations légales à compléter), shop.not-publishable"
                    + " (boutique suspendue ou fermée) ou shop.subscription-required (abonnement pas actif)")
    ShopResponse publish(@PathVariable UUID shopId) {
        return ShopResponse.of(settings.publish());
    }

    @PostMapping("/shops/{shopId}/unpublish")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(summary = "Dépublier la boutique", description = "La vitrine n'est plus visible ; rien n'est effacé.")
    @ApiResponse(responseCode = "200", description = "La boutique, redevenue brouillon")
    ShopResponse unpublish(@PathVariable UUID shopId) {
        return ShopResponse.of(settings.unpublish());
    }

    @PostMapping("/shops/{shopId}/closure")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @RecentAuth
    @Operation(
            summary = "Fermer la boutique",
            description = "Réservé au propriétaire, avec une authentification de moins de 10 minutes et le nom de la"
                    + " boutique retapé. La vitrine est fermée et l'abonnement s'arrête. L'argent en cours est reversé ou"
                    + " remboursé avant la fermeture du compte de paiement. 30 jours plus tard, après un avis, l'identité"
                    + " du vendeur, les photos et l'identité des clients sont effacées ; les montants et les factures"
                    + " restent. Sans effet si la boutique est déjà fermée.")
    @ApiResponse(responseCode = "202", description = "Boutique fermée, effacement à venir")
    @ApiResponse(responseCode = "400", description = "shop.name-mismatch")
    @ApiResponse(responseCode = "403", description = "auth.forbidden, auth.reauthentication-required")
    @ApiResponse(responseCode = "409", description = "shop.orders-in-progress")
    ResponseEntity<ClosureResponse> close(
            @PathVariable UUID shopId, @RequestBody ClosureRequest body, @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.accepted()
                .body(closures.close(ShopContext.require(), body.name(), UUID.fromString(jwt.getSubject())));
    }

    @GetMapping("/shops/{shopId}/closure")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(summary = "Où en est la fermeture", description = "204 si la boutique n'est pas fermée.")
    @ApiResponse(responseCode = "200", description = "La fermeture en cours")
    @ApiResponse(responseCode = "204", description = "Boutique ouverte")
    ResponseEntity<ClosureResponse> closure(@PathVariable UUID shopId) {
        return closures.find(ShopContext.require())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}
