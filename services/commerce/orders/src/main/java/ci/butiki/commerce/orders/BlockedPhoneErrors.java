package ci.butiki.commerce.orders;

import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(assignableTypes = BlockedPhoneController.class)
@org.springframework.core.annotation.Order(Ordered.HIGHEST_PRECEDENCE)
class BlockedPhoneErrors {

    @ExceptionHandler({
        InvalidBlockedPhoneException.class,
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class
    })
    ResponseEntity<ProblemDetail> invalid() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setTitle("Numéro invalide");
        problem.setProperty("code", "blocked-phone.invalid");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(problem);
    }
}
