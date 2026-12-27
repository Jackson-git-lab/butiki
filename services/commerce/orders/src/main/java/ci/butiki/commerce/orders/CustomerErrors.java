package ci.butiki.commerce.orders;

import java.util.List;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(assignableTypes = CustomerController.class)
@org.springframework.core.annotation.Order(Ordered.HIGHEST_PRECEDENCE)
class CustomerErrors {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> rejected(CustomerRejectedException e) {
        var spec = switch (e.reason()) {
            case INVALID -> new Spec(HttpStatus.BAD_REQUEST, "customer.invalid", "Client invalide");
            case NOT_FOUND -> new Spec(HttpStatus.NOT_FOUND, "customer.not-found", "Client introuvable");
            case EMAIL_TAKEN ->
                new Spec(
                        HttpStatus.CONFLICT, "customer.email-taken", "Cette adresse e-mail est déjà celle d'un client");
            case ERASED -> new Spec(HttpStatus.CONFLICT, "customer.erased", "Client effacé");
            case ORDERS_IN_PROGRESS ->
                new Spec(
                        HttpStatus.CONFLICT,
                        "customer.orders-in-progress",
                        "Une commande de ce client n'est pas terminée");
            case CONFLICT -> new Spec(HttpStatus.CONFLICT, "customer.conflict", "Client modifié entre-temps");
        };
        ProblemDetail problem = ProblemDetail.forStatus(spec.status());
        problem.setTitle(spec.title());
        problem.setProperty("code", spec.code());
        if (!e.fields().isEmpty()) {
            problem.setProperty("fields", e.fields());
        }
        return ResponseEntity.status(spec.status()).body(problem);
    }

    /** Deux modifications simultanées : la seconde est refusée plutôt que d'écraser la première. */
    @ExceptionHandler
    ResponseEntity<ProblemDetail> concurrent(ObjectOptimisticLockingFailureException e) {
        return rejected(new CustomerRejectedException(CustomerRejectedException.Reason.CONFLICT));
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> unreadable(HttpMessageNotReadableException e) {
        return rejected(new CustomerRejectedException(CustomerRejectedException.Reason.INVALID, List.of("body")));
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> badPath(MethodArgumentTypeMismatchException e) {
        return rejected(new CustomerRejectedException(CustomerRejectedException.Reason.NOT_FOUND));
    }

    private record Spec(HttpStatus status, String code, String title) {}
}
