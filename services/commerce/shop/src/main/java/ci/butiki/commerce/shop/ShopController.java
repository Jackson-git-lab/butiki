package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.ShopContext;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Boutique")
class ShopController {

    private final ShopRepository shops;
    private final ShopCreation creation;

    ShopController(ShopRepository shops, ShopCreation creation) {
        this.shops = shops;
        this.creation = creation;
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
            description = "shop.incomplete, shop.name-invalid, shop.color-invalid, slug.invalid ou slug.reserved")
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

    @GetMapping("/shops/{shopId}")
    @Operation(summary = "Lire sa boutique", description = "Réservé au propriétaire et aux employés de la boutique.")
    @ApiResponse(responseCode = "200", description = "La boutique")
    @ApiResponse(responseCode = "403", description = "auth.forbidden : le jeton ne donne pas accès à cette boutique")
    ResponseEntity<ShopResponse> get(@PathVariable UUID shopId) {
        // shopId est déjà la boutique courante (vérifiée par ShopRequestInterceptor) : le repository ne voit qu'elle.
        return shops.findById(ShopContext.require())
                .map(ShopResponse::of)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
