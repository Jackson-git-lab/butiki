package ci.butiki.payments.payment;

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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Paiement d'une commande par son lien signé, sans connexion. */
@RestController
@Tag(name = "Paiement")
@RequestMapping("/payments/public/{paymentToken}")
class PublicPaymentController {

    private static final String CLIENT_IP = "X-Client-Ip";

    private final Payments payments;
    private final PaymentStatusRateLimiter limiter;

    PublicPaymentController(Payments payments, PaymentStatusRateLimiter limiter) {
        this.payments = payments;
        this.limiter = limiter;
    }

    @GetMapping
    @Operation(
            summary = "Suivre le paiement d'une commande",
            description = "État du dernier essai. Juste après la commande, la réponse peut être 404 le temps que la"
                    + " demande soit enregistrée. Un jeton faux et une commande inconnue reçoivent la même réponse.")
    @ApiResponse(responseCode = "200", description = "L'état du paiement")
    @ApiResponse(responseCode = "404", description = "Jeton faux ou commande inconnue")
    @ApiResponse(responseCode = "429", description = "payment.too-many : réessayer après Retry-After")
    ResponseEntity<PaymentStatusResponse> status(@PathVariable String paymentToken, HttpServletRequest request) {
        return answer(request, paymentToken, () -> payments.find(paymentToken));
    }

    @PostMapping("/attempts")
    @Operation(
            summary = "Réessayer de payer",
            description = "Après un échec, avant la fin du délai. Un essai déjà ouvert est renvoyé tel quel.")
    @ApiResponse(responseCode = "200", description = "L'état du nouvel essai")
    @ApiResponse(responseCode = "404", description = "Jeton faux ou commande inconnue")
    @ApiResponse(responseCode = "409", description = "payment.not-retryable")
    @ApiResponse(responseCode = "429", description = "payment.too-many : réessayer après Retry-After")
    ResponseEntity<PaymentStatusResponse> attempt(@PathVariable String paymentToken, HttpServletRequest request) {
        return answer(request, paymentToken, () -> payments.retry(paymentToken));
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> notRetryable(Payments.NotRetryableException e) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        problem.setTitle("Cette commande ne peut plus être payée");
        problem.setProperty("code", "payment.not-retryable");
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> tooMany(TooManyMissesException e) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.TOO_MANY_REQUESTS);
        problem.setTitle("Trop de recherches");
        problem.setProperty("code", "payment.too-many");
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(e.retryAfter.toSeconds()))
                .cacheControl(CacheControl.noStore())
                .body(problem);
    }

    private ResponseEntity<PaymentStatusResponse> answer(
            HttpServletRequest request, String token, Supplier<Optional<Payment>> search) {
        // Le service n'est joignable que par la passerelle, qui écrase X-Client-Ip ; sinon, la connexion.
        String forwarded = request.getHeader(CLIENT_IP);
        String ip = forwarded == null || forwarded.isBlank() ? request.getRemoteAddr() : forwarded.strip();
        Optional<Duration> blocked = limiter.blocked(ip);
        if (blocked.isPresent()) {
            throw new TooManyMissesException(blocked.get());
        }
        Optional<Payment> payment = search.get();
        if (payment.isEmpty()) {
            // Un lien authentique dont la demande n'est pas encore enregistrée n'est pas une énumération.
            if (!payments.genuine(token)) {
                limiter.miss(ip);
            }
            return ResponseEntity.notFound().build();
        }
        // Jamais en cache partagé : l'adresse du lien est un secret.
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(view(payment.get()));
    }

    private PaymentStatusResponse view(Payment payment) {
        boolean open = payment.status == PaymentStatus.REQUESTED && payments.open(payment);
        return new PaymentStatusResponse(
                payment.status,
                open ? payment.redirectUrl : null,
                payment.deadlineAt,
                payment.grossAmount,
                payment.feeAmount,
                payment.currency,
                payments.retryable(payment));
    }

    private static class TooManyMissesException extends RuntimeException {

        private final transient Duration retryAfter;

        TooManyMissesException(Duration retryAfter) {
            this.retryAfter = retryAfter;
        }
    }
}
