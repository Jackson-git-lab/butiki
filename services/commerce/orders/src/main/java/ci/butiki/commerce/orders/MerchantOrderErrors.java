package ci.butiki.commerce.orders;

import java.util.List;
import java.util.NoSuchElementException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(assignableTypes = MerchantOrderController.class)
class MerchantOrderErrors {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> notFound(NoSuchElementException e) {
        return problem(HttpStatus.NOT_FOUND, "order.not-found", "Commande introuvable", null);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> forbidden(IllegalTransitionException e) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        problem.setTitle("Changement de statut impossible");
        problem.setProperty("code", "order.transition-forbidden");
        problem.setProperty("from", e.getFrom());
        problem.setProperty("to", e.getTo());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
    }

    /** Deux changements simultanés sur la commande : le second est refusé, le client relit et réessaie. */
    @ExceptionHandler
    ResponseEntity<ProblemDetail> concurrent(ObjectOptimisticLockingFailureException e) {
        return problem(HttpStatus.CONFLICT, "order.conflict", "Commande modifiée entre-temps", null);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> invalidBody(MethodArgumentNotValidException e) {
        List<String> fields = e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField())
                .distinct()
                .toList();
        return invalid(fields.isEmpty() ? List.of("body") : fields);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> refundRejected(RefundRejectedException e) {
        return invalid(e.getFields());
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> unreadable(HttpMessageNotReadableException e) {
        return invalid(List.of("status"));
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> badParameter(MethodArgumentTypeMismatchException e) {
        return invalid(List.of(e.getName()));
    }

    private static ResponseEntity<ProblemDetail> invalid(List<String> fields) {
        return problem(HttpStatus.BAD_REQUEST, "order.invalid", "Requête invalide", fields);
    }

    private static ResponseEntity<ProblemDetail> problem(
            HttpStatus status, String code, String title, List<String> fields) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        problem.setProperty("code", code);
        if (fields != null) {
            problem.setProperty("fields", fields);
        }
        return ResponseEntity.status(status).body(problem);
    }
}
