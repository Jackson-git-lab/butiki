package ci.butiki.commerce.orders;

import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(assignableTypes = MerchantStatsController.class)
@org.springframework.core.annotation.Order(Ordered.HIGHEST_PRECEDENCE)
class StatsErrors {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> rejected(StatsRejectedException e) {
        return invalidPeriod();
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> unreadable(MethodArgumentTypeMismatchException e) {
        return invalidPeriod();
    }

    private static ResponseEntity<ProblemDetail> invalidPeriod() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setTitle("Période invalide");
        problem.setProperty("code", "stats.invalid-period");
        return ResponseEntity.badRequest().body(problem);
    }
}
