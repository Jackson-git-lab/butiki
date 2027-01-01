package ci.butiki.commerce.orders;

import ci.butiki.security.ResourceServerAutoConfiguration;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Création de commande, ouverte aux invités comme aux clients connectés. La route n'est pas sous
 * {@code /public} : le jeton y est ignoré, alors qu'ici il sert à rattacher la commande au compte
 * ({@code butiki.security.optional-auth-paths}).
 */
@RestController
@Tag(name = "Vitrine")
class PlaceOrderController {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    static final String REPLAYED = "Idempotent-Replayed";

    private final Checkout checkout;
    private final PaymentTokens paymentTokens;
    private final PromoRateLimiter promoLimiter;
    private final ClientIpFingerprint ipFingerprint;

    PlaceOrderController(
            Checkout checkout,
            PaymentTokens paymentTokens,
            PromoRateLimiter promoLimiter,
            ClientIpFingerprint ipFingerprint) {
        this.checkout = checkout;
        this.paymentTokens = paymentTokens;
        this.promoLimiter = promoLimiter;
        this.ipFingerprint = ipFingerprint;
    }

    @PostMapping("/orders")
    @Operation(
            summary = "Passer commande",
            description = "Prix, frais de livraison et frais de paiement sont recalculés par le serveur. Le client"
                    + " envoie le montant qu'il a vu : s'il diffère, la commande est refusée. Avec la même clé d'idempotence et le même"
                    + " contenu, un nouvel envoi renvoie la commande déjà créée, sans le jeton de suivi (donné une seule"
                    + " fois, à la création : la base n'en garde que l'empreinte). Avec promoCode, la remise est déduite"
                    + " des articles ; un code refusé rend 409 promo.rejected, sans commande.")
    @ApiResponse(responseCode = "201", description = "Commande créée")
    @ApiResponse(
            responseCode = "200",
            description = "Commande déjà créée avec cette clé (en-tête Idempotent-Replayed: true)")
    @ApiResponse(
            responseCode = "400",
            description = "order.invalid (champs dans fields), order.idempotency-key-missing,"
                    + " delivery.unknown-area ou delivery.pickup-unavailable")
    @ApiResponse(responseCode = "401", description = "Jeton présent mais invalide ou révoqué (auth.invalid-token)")
    @ApiResponse(responseCode = "404", description = "shop.not-found : boutique inconnue ou pas encore en ligne")
    @ApiResponse(
            responseCode = "409",
            description = "order.cart-changed (panier recalculé dans cart, y compris quand une autre commande a pris le"
                    + " stock entre-temps), order.total-changed (total actuel dans payableAmount) ou promo.rejected (reason,"
                    + " minOrderAmount si le minimum n'est pas atteint, et le panier sans remise dans cart),"
                    + " delivery.pickup-point-required ou delivery.pickup-point-unavailable")
    @ApiResponse(
            responseCode = "422",
            description = "order.payment-method-unavailable, order.idempotency-key-reused ou order.unavailable"
                    + " (commande impossible à enregistrer)")
    @ApiResponse(
            responseCode = "429",
            description = "order.too-many ou promo.too-many (trop de codes différents essayés) : réessayer après"
                    + " Retry-After")
    @ApiResponse(
            responseCode = "503",
            description = "order.stock-busy : article très demandé, réessayer après Retry-After (1 s)")
    ResponseEntity<PlacedOrderResponse> placeOrder(
            @Parameter(description = "UUID tiré par le navigateur pour cette commande", required = true)
                    @RequestHeader(name = IDEMPOTENCY_KEY, required = false)
                    String idempotencyKey,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody PlaceOrderRequest request,
            HttpServletRequest http) {
        PromoPricing.normalize(request.promoCode())
                .ifPresent(code -> promoLimiter
                        .acquire(
                                request.shopSlug().strip().toLowerCase(Locale.ROOT),
                                PublicTrackingController.clientIp(http),
                                code)
                        .ifPresent(wait -> {
                            throw PromoRateLimiter.tooMany(wait);
                        }));
        Checkout.Placement placement = checkout.place(
                request,
                parseKey(idempotencyKey),
                accountOf(jwt),
                ipFingerprint.of(PublicTrackingController.clientIp(http)));
        var response = ResponseEntity.status(placement.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore());
        if (placement.replayed()) {
            response.header(REPLAYED, "true");
        }
        Order order = placement.order();
        String paymentToken = order.getPaymentMethod().isOnline() ? paymentTokens.issue(order.getId()) : null;
        return response.body(PlacedOrderResponse.of(order, placement.trackingToken(), paymentToken));
    }

    private static UUID parseKey(String value) {
        if (value == null) {
            return null;
        }
        try {
            return UUID.fromString(value.strip());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Le compte vient du jeton, jamais du corps : un client ne peut pas commander au nom d'un autre. */
    private static UUID accountOf(Jwt jwt) {
        if (jwt == null) {
            return null;
        }
        List<String> roles = jwt.getClaimAsStringList(ResourceServerAutoConfiguration.ROLES);
        if (roles == null || !roles.contains("CUSTOMER")) {
            return null;
        }
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException | NullPointerException e) {
            return null;
        }
    }
}
