package ci.butiki.payments.refund;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(assignableTypes = RefundController.class)
class RefundErrors {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> notFound(RefundController.NotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "refund.not-found", "Remboursement inconnu");
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> notRetryable(Refunds.NotRetryableException e) {
        return problem(HttpStatus.CONFLICT, "refund.not-retryable", "Ce remboursement ne peut pas être relancé");
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String title) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        problem.setProperty("code", code);
        return ResponseEntity.status(status).body(problem);
    }
}
