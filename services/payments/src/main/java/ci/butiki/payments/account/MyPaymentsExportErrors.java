package ci.butiki.payments.account;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(assignableTypes = MyPaymentsExportController.class)
class MyPaymentsExportErrors {

    private static final Logger LOG = LoggerFactory.getLogger(MyPaymentsExportErrors.class);

    @ExceptionHandler
    ResponseEntity<ProblemDetail> refused(SubjectLookup.RefusedException e) {
        var headers = new HttpHeaders();
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.valueOf(e.status()));
        problem.setTitle("Export refusé");
        problem.setProperty("code", e.code());
        if (e.retryAfterSeconds() != null) {
            problem.setProperty("retryAfterSeconds", e.retryAfterSeconds());
            headers.set(HttpHeaders.RETRY_AFTER, Long.toString(e.retryAfterSeconds()));
        }
        return ResponseEntity.status(e.status()).headers(headers).body(problem);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> unavailable(SubjectLookup.UnavailableException e) {
        LOG.warn(
                "Export impossible, Identité injoignable : {}",
                e.getCause().getClass().getSimpleName());
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.SERVICE_UNAVAILABLE);
        problem.setTitle("Export momentanément indisponible");
        problem.setProperty("code", "privacy.unavailable");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(problem);
    }
}
