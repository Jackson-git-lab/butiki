package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Panier de la vitrine, sans connexion. L'identifiant du panier est tiré au hasard par le navigateur (UUID) :
 * impossible à deviner, il sert de clé.
 */
@RestController
@Tag(name = "Vitrine")
class PublicCartController {

    private static final String DELIVERY_AREA =
            "Commune de livraison : ajoute les frais de sa zone (400 delivery.unknown-area si aucune zone ne la livre)";
    private static final String PROMO =
            "Code promo saisi (sans état, comme la commune) : remise sur les articles, ou promoProblem s'il est refusé";
    private static final String PICKUP =
            "Retrait à la boutique, sans frais (400 delivery.pickup-unavailable si la boutique ne le propose pas)";

    private static final String PICKUP_POINT =
            "Point de retrait choisi (avec pickup) ; obligatoire si la boutique en propose plusieurs";

    private final ShopDirectory directory;
    private final Carts carts;
    private final Delivery delivery;
    private final OnlinePayments onlinePayments;
    private final PromoPricing promoPricing;
    private final PromoRateLimiter promoLimiter;

    PublicCartController(
            ShopDirectory directory,
            Carts carts,
            Delivery delivery,
            OnlinePayments onlinePayments,
            PromoPricing promoPricing,
            PromoRateLimiter promoLimiter) {
        this.directory = directory;
        this.carts = carts;
        this.delivery = delivery;
        this.onlinePayments = onlinePayments;
        this.promoPricing = promoPricing;
        this.promoLimiter = promoLimiter;
    }

    @GetMapping("/public/shops/{slug}/delivery")
    @Operation(
            summary = "Livraison de la boutique",
            description = "Zones (communes, prix, délai), retrait, livraison offerte, moyens de paiement et, pour"
                    + " le paiement en ligne, les taux de ses frais.")
    @ApiResponse(responseCode = "200", description = "Les réglages de livraison")
    @ApiResponse(responseCode = "404", description = "Boutique inconnue ou pas encore en ligne")
    ResponseEntity<DeliveryResponse> getShopDelivery(@PathVariable String slug) {
        return directory
                .publishedShopId(slug)
                .map(shopId -> ShopContext.run(shopId, delivery::get))
                .map(options -> ResponseEntity.ok().body(options))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/public/shops/{slug}/carts/{cartId}")
    @Operation(
            summary = "Panier",
            description = "Recalculé avec les prix et le stock du moment ; vide s'il n'existe pas. Avec promo, la"
                    + " remise du code est déduite des articles ; un code refusé n'empêche pas le panier : il est"
                    + " rendu sans remise, avec promoProblem.")
    @ApiResponse(responseCode = "200", description = "Le panier")
    @ApiResponse(responseCode = "404", description = "Boutique inconnue ou pas encore en ligne")
    @ApiResponse(
            responseCode = "429",
            description = "promo.too-many : trop de codes différents essayés, réessayer après Retry-After")
    ResponseEntity<PricedCart> getCart(
            @PathVariable String slug,
            @PathVariable UUID cartId,
            @Parameter(description = DELIVERY_AREA) @RequestParam(required = false) String area,
            @Parameter(description = PICKUP) @RequestParam(defaultValue = "false") boolean pickup,
            @Parameter(description = PROMO) @RequestParam(required = false) String promo,
            HttpServletRequest request) {
        String ip = PublicTrackingController.clientIp(request);
        return inShop(slug, shopId -> priced(slug, shopId, carts.get(shopId, cartId), area, pickup, promo, ip));
    }

    @PutMapping("/public/shops/{slug}/carts/{cartId}")
    @Operation(
            summary = "Remplacer le panier",
            description = "Ajout, retrait et quantités : le panier complet est envoyé. Les produits inconnus de la"
                    + " boutique sont rendus indisponibles et ne sont pas enregistrés.")
    @ApiResponse(responseCode = "200", description = "Le panier recalculé")
    @ApiResponse(responseCode = "400", description = "Trop de lignes (cart.invalid)")
    @ApiResponse(responseCode = "404", description = "Boutique inconnue ou pas encore en ligne")
    @ApiResponse(
            responseCode = "429",
            description = "cart.too-many : trop de nouveaux paniers depuis cette adresse, réessayer après Retry-After")
    ResponseEntity<PricedCart> replaceCart(
            @PathVariable String slug,
            @PathVariable UUID cartId,
            @RequestBody CartRequest request,
            @Parameter(description = DELIVERY_AREA) @RequestParam(required = false) String area,
            @Parameter(description = PICKUP) @RequestParam(defaultValue = "false") boolean pickup,
            HttpServletRequest servletRequest) {
        String ip = PublicTrackingController.clientIp(servletRequest);
        return inShop(slug, shopId -> withDelivery(carts.replace(shopId, cartId, request, ip), area, pickup));
    }

    @PostMapping("/public/shops/{slug}/carts/{cartId}/validate")
    @Operation(
            summary = "Valider le panier",
            description = "Revérifie prix et stock avant la commande. 409 si une ligne pose problème : le corps dit"
                    + " laquelle (prix changé, stock insuffisant, retiré de la vente). Avec la livraison choisie,"
                    + " paymentOptions donne les frais et le montant à payer par moyen de paiement.")
    @ApiResponse(responseCode = "200", description = "Panier prêt pour la commande")
    @ApiResponse(
            responseCode = "409",
            description = "Panier vide ou à corriger, delivery.pickup-point-required ou"
                    + " delivery.pickup-point-unavailable")
    @ApiResponse(responseCode = "404", description = "Boutique inconnue ou pas encore en ligne")
    @ApiResponse(
            responseCode = "429",
            description = "promo.too-many : trop de codes différents essayés, réessayer après Retry-After")
    ResponseEntity<PricedCart> validateCart(
            @PathVariable String slug,
            @PathVariable UUID cartId,
            @Parameter(description = DELIVERY_AREA) @RequestParam(required = false) String area,
            @Parameter(description = PICKUP) @RequestParam(defaultValue = "false") boolean pickup,
            @Parameter(description = PROMO) @RequestParam(required = false) String promo,
            @Parameter(description = PICKUP_POINT) @RequestParam(required = false) UUID pickupPointId,
            HttpServletRequest request) {
        String ip = PublicTrackingController.clientIp(request);
        var response = inShop(slug, shopId -> {
            PricedCart cart = priced(slug, shopId, carts.get(shopId, cartId), area, pickup, promo, ip);
            if (pickup) {
                delivery.pickupPoint(pickupPointId);
            }
            return withPaymentOptions(shopId, cart);
        });
        if (response.getBody() == null || response.getBody().ready()) {
            return response;
        }
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .headers(response.getHeaders())
                .body(response.getBody());
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> invalid(Carts.InvalidCartException e) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setTitle("Panier invalide");
        problem.setProperty("code", "cart.invalid");
        return ResponseEntity.badRequest().body(problem);
    }

    /**
     * La remise du code promo, puis la livraison : ses frais se calculent sur les articles après remise (une remise
     * peut faire perdre la livraison offerte, ou la faire gagner si le seuil est mesuré avant).
     */
    private PricedCart priced(
            String slug, UUID shopId, PricedCart cart, String area, boolean pickup, String promo, String ip) {
        Optional<String> code = PromoPricing.normalize(promo);
        if (code.isPresent() && cart.totalAmount() > 0) {
            promoLimiter.acquire(slug.toLowerCase(Locale.ROOT), ip, code.get()).ifPresent(wait -> {
                throw PromoRateLimiter.tooMany(wait);
            });
        }
        PromoEvaluation evaluation = promoPricing.evaluate(promo, cart.totalAmount(), cart.currency());
        return withDelivery(cart.withPromo(evaluation), area, pickup);
    }

    /** Frais de livraison ajoutés si le client a choisi sa commune ou le retrait ; sinon le panier seul. */
    private PricedCart withDelivery(PricedCart cart, String area, boolean pickup) {
        if (pickup) {
            return cart.withDelivery(delivery.quote(cart.discountedAmount(), null));
        }
        if (area != null && !area.isBlank()) {
            return cart.withDelivery(delivery.quote(cart.discountedAmount(), area));
        }
        return cart;
    }

    private PricedCart withPaymentOptions(UUID shopId, PricedCart cart) {
        if (!cart.ready() || cart.delivery() == null) {
            return cart;
        }
        long price = cart.payableAmount();
        List<PaymentQuote> options = new ArrayList<>();
        if (delivery.currentSettings().isCashOnDeliveryEnabled()) {
            options.add(new PaymentQuote(PaymentMethod.CASH_ON_DELIVERY, 0, price));
        }
        onlinePayments
                .terms(shopId)
                .ifPresent(terms -> terms.charge(price)
                        .ifPresent(charge -> terms.methods()
                                .forEach(method -> options.add(
                                        new PaymentQuote(method, charge.feeAmount(), charge.payableAmount())))));
        return cart.withPaymentOptions(options);
    }

    private ResponseEntity<PricedCart> inShop(String slug, Function<UUID, PricedCart> work) {
        return directory
                .publishedShopId(slug)
                .map(shopId -> ShopContext.run(shopId, () -> work.apply(shopId)))
                .map(cart ->
                        ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cart))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
