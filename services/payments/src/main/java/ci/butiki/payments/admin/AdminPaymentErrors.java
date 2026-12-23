package ci.butiki.payments.admin;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(assignableTypes = AdminPaymentController.class)
class AdminPaymentErrors {

    static class InvalidFilterException extends RuntimeException {}

    static class NotFoundException extends RuntimeException {}

    @ExceptionHandler({InvalidFilterException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<ProblemDetail> invalidFilter(Exception e) {
        return problem(HttpStatus.BAD_REQUEST, "payment.invalid-filter", "Paramètre invalide");
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> notFound(NotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "payment.not-found", "Paiement inconnu");
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String title) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        problem.setProperty("code", code);
        return ResponseEntity.status(status).body(problem);
    }
}
