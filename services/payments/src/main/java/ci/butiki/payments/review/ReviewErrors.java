package ci.butiki.payments.review;

import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(assignableTypes = TransferReviewApi.class)
class ReviewErrors {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> rejected(ReviewRejectedException e) {
        return problem(e.reason());
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> takenOver(TakenOverException e) {
        return problem(ReviewRejectedException.Reason.BUSY);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> unreadable(HttpMessageNotReadableException e) {
        return problem(ReviewRejectedException.Reason.INVALID_DECISION);
    }

    private static ResponseEntity<ProblemDetail> problem(ReviewRejectedException.Reason reason) {
        ProblemDetail problem = ProblemDetail.forStatus(reason.status);
        problem.setTitle(reason.title);
        problem.setProperty("code", reason.code);
        return ResponseEntity.status(reason.status).body(problem);
    }
}
