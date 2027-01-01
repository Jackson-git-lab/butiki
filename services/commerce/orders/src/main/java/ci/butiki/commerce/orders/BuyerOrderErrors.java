package ci.butiki.commerce.orders;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(assignableTypes = BuyerOrderController.class)
class BuyerOrderErrors {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> notFound(BuyerNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, e.code(), e.getMessage());
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> secondFactor(BuyerSecondFactorException e) {
        return problem(HttpStatus.FORBIDDEN, "mfa.required", "Saisissez d'abord le code de validation en deux étapes");
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String title) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        problem.setProperty("code", code);
        return ResponseEntity.status(status).body(problem);
    }
}
