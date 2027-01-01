package ci.butiki.commerce.subscriptions;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Corps illisible (date ou montant mal formé) : même code que les autres refus d'un changement d'offre. */
@RestControllerAdvice(assignableTypes = AdminPlanController.class)
class AdminPlanErrors {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> unreadable(HttpMessageNotReadableException e) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setTitle("Changement d'offre invalide");
        problem.setProperty("code", "plans.change-invalid");
        return ResponseEntity.badRequest().body(problem);
    }
}
