package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.subscriptions.SubscriptionRejectedException.Reason;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lien de renouvellement reçu par message : il ne permet que de payer la période qu'il désigne, sans connexion. Un
 * jeton faux, une période déjà payée et une boutique inconnue reçoivent la même réponse 404.
 */
@RestController
@Tag(name = "Abonnement")
class PublicRenewalController {

    private static final String CLIENT_IP = "X-Client-Ip";

    private final SubscriptionPayments payments;
    private final RenewalLinks links;
    private final RenewalRateLimiter limiter;

    PublicRenewalController(
            SubscriptionPayments payments, SubscriptionProperties properties, RenewalRateLimiter limiter) {
        this.payments = payments;
        this.links = new RenewalLinks(properties.renewalLinkKey());
        this.limiter = limiter;
    }

    /** @param expectedGrossAmount total vu sur la page ; s'il a changé depuis, le paiement est refusé (409) */
    record RenewalCheckoutRequest(Long expectedGrossAmount) {}

    @GetMapping("/public/renewals/{token}")
    @Operation(
            summary = "Page du lien de renouvellement",
            description = "L'offre, la période due et le prix avec les frais. Rien d'autre : ni facture, ni donnée"
                    + " personnelle, ni changement d'offre.")
    @ApiResponse(responseCode = "200", description = "La période à payer")
    @ApiResponse(responseCode = "404", description = "Jeton faux ou période qui n'est plus due")
    @ApiResponse(responseCode = "429", description = "subscription.too-many : réessayer après Retry-After")
    ResponseEntity<SubscriptionPayments.RenewalPage> page(@PathVariable String token, HttpServletRequest request) {
        return answer(request, token, link -> payments.renewalPage(link));
    }

    @PostMapping("/public/renewals/{token}/checkout")
    @Operation(
            summary = "Payer la période du lien",
            description =
                    "Ouvre l'échéance de cette seule période (ou rend celle qui est ouverte) et demande le paiement."
                            + " Même réponse qu'un paiement lancé depuis le back-office.")
    @ApiResponse(responseCode = "200", description = "L'échéance et le jeton de paiement")
    @ApiResponse(responseCode = "404", description = "Jeton faux ou période qui n'est plus due")
    @ApiResponse(responseCode = "409", description = "subscription.payment-unavailable ou subscription.amount-changed")
    @ApiResponse(responseCode = "429", description = "subscription.too-many : réessayer après Retry-After")
    ResponseEntity<CheckoutResponse> checkout(
            @PathVariable String token,
            @RequestBody(required = false) RenewalCheckoutRequest body,
            HttpServletRequest request) {
        Long expected = body == null ? null : body.expectedGrossAmount();
        return answer(request, token, link -> payments.renewalCheckout(link, expected));
    }

    private <T> ResponseEntity<T> answer(
            HttpServletRequest request,
            String token,
            java.util.function.Function<RenewalLinks.Link, Optional<T>> work) {
        String forwarded = request.getHeader(CLIENT_IP);
        // Le service n'est joignable que par la passerelle, qui écrase X-Client-Ip ; sinon, la connexion.
        String ip = forwarded == null || forwarded.isBlank() ? request.getRemoteAddr() : forwarded.strip();
        Optional<Duration> blocked = limiter.blocked(ip);
        if (blocked.isPresent()) {
            throw new TooManyMissesException(blocked.get());
        }
        Optional<T> found = links.verify(token).flatMap(link -> unknownAsEmpty(() -> work.apply(link)));
        if (found.isEmpty()) {
            limiter.miss(ip);
            return ResponseEntity.notFound().build();
        }
        // Jamais en cache partagé : l'adresse du lien est un secret.
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(found.get());
    }

    /** Boutique inconnue ou fermée : même réponse qu'un jeton faux. */
    private static <T> Optional<T> unknownAsEmpty(Supplier<Optional<T>> work) {
        try {
            return work.get();
        } catch (SubscriptionRejectedException e) {
            if (e.reason() == Reason.NOT_FOUND || e.reason() == Reason.CLOSED) {
                return Optional.empty();
            }
            throw e;
        }
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> tooMany(TooManyMissesException e) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.TOO_MANY_REQUESTS);
        problem.setTitle("Trop de recherches");
        problem.setProperty("code", "subscription.too-many");
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(e.retryAfter.toSeconds()))
                .cacheControl(CacheControl.noStore())
                .body(problem);
    }

    private static class TooManyMissesException extends RuntimeException {

        private final transient Duration retryAfter;

        TooManyMissesException(Duration retryAfter) {
            this.retryAfter = retryAfter;
        }
    }
}
