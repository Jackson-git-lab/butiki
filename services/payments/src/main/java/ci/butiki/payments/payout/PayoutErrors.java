package ci.butiki.payments.payout;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(assignableTypes = PayoutController.class)
class PayoutErrors {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> notFound(PayoutController.NotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "payout.not-found", "Reversement inconnu");
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> notRetryable(Payouts.NotRetryableException e) {
        return problem(HttpStatus.CONFLICT, "payout.not-retryable", "Ce reversement ne peut pas être relancé");
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String title) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        problem.setProperty("code", code);
        return ResponseEntity.status(status).body(problem);
    }
}
