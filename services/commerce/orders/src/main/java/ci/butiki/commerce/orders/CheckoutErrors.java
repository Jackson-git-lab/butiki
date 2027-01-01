package ci.butiki.commerce.orders;

import ci.butiki.commerce.catalog.StockBusyException;
import java.util.List;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Refus de commande au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(assignableTypes = PlaceOrderController.class)
@org.springframework.core.annotation.Order(Ordered.HIGHEST_PRECEDENCE)
class CheckoutErrors {

    private final DeliveryErrors deliveryErrors = new DeliveryErrors();

    @ExceptionHandler
    ResponseEntity<ProblemDetail> rejected(OrderRejectedException e) {
        var spec = switch (e.reason()) {
            case INVALID -> new Spec(HttpStatus.BAD_REQUEST, "order.invalid", "Commande invalide");
            case KEY_MISSING ->
                new Spec(HttpStatus.BAD_REQUEST, "order.idempotency-key-missing", "Clé d'idempotence manquante");
            case SHOP_NOT_FOUND -> new Spec(HttpStatus.NOT_FOUND, "shop.not-found", "Boutique introuvable");
            case CART_CHANGED ->
                new Spec(HttpStatus.CONFLICT, "order.cart-changed", "Le panier a changé depuis votre dernière visite");
            case TOTAL_CHANGED -> new Spec(HttpStatus.CONFLICT, "order.total-changed", "Le total à payer a changé");
            case PAYMENT_METHOD_UNAVAILABLE ->
                new Spec(
                        HttpStatus.UNPROCESSABLE_CONTENT,
                        "order.payment-method-unavailable",
                        "Moyen de paiement indisponible");
            case KEY_REUSED ->
                new Spec(
                        HttpStatus.UNPROCESSABLE_CONTENT,
                        "order.idempotency-key-reused",
                        "Clé d'idempotence déjà utilisée pour une autre commande");
            case TOO_MANY ->
                new Spec(HttpStatus.TOO_MANY_REQUESTS, "order.too-many", "Trop de commandes avec ce numéro");
            case PROMO_REJECTED ->
                new Spec(HttpStatus.CONFLICT, "promo.rejected", "Le code promo n'est pas applicable");
            case UNAVAILABLE ->
                new Spec(HttpStatus.UNPROCESSABLE_CONTENT, "order.unavailable", "Commande impossible à enregistrer");
        };
        ProblemDetail problem = ProblemDetail.forStatus(spec.status());
        problem.setTitle(spec.title());
        problem.setProperty("code", spec.code());
        if (!e.fields().isEmpty()) {
            problem.setProperty("fields", e.fields());
        }
        if (e.promoProblem() != null) {
            problem.setProperty("reason", e.promoProblem().reason());
            if (e.promoProblem().minOrderAmount() != null) {
                problem.setProperty("minOrderAmount", e.promoProblem().minOrderAmount());
            }
        }
        if (e.cart() != null) {
            problem.setProperty("cart", e.cart());
        }
        if (e.payableAmount() != null) {
            problem.setProperty("payableAmount", e.payableAmount());
        }
        var response = ResponseEntity.status(spec.status());
        if (e.retryAfter() != null) {
            response.header(
                    HttpHeaders.RETRY_AFTER, Long.toString(e.retryAfter().toSeconds()));
        }
        return response.body(problem);
    }

    /** Livraison refusée : commune non livrée, retrait non proposé (mêmes codes que le panier). */
    @ExceptionHandler
    ResponseEntity<ProblemDetail> delivery(DeliveryRejectedException e) {
        return deliveryErrors.rejected(e);
    }

    /** Un article très demandé : les réservations simultanées se sont gênées, réessayer tout de suite suffit. */
    @ExceptionHandler
    ResponseEntity<ProblemDetail> stockBusy(StockBusyException e) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.SERVICE_UNAVAILABLE);
        problem.setTitle("Stock très sollicité, réessayez");
        problem.setProperty("code", "order.stock-busy");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, "1")
                .body(problem);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> invalidFields(MethodArgumentNotValidException e) {
        List<String> fields = e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField())
                .distinct()
                .toList();
        return rejected(OrderRejectedException.invalid(fields.isEmpty() ? List.of("body") : fields));
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> unreadable(HttpMessageNotReadableException e) {
        return rejected(OrderRejectedException.invalid(List.of("body")));
    }

    private record Spec(HttpStatus status, String code, String title) {}
}
