package ci.butiki.payments.risk;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(assignableTypes = RiskController.class)
class RiskErrors {

    static class InvalidFilterException extends RuntimeException {}

    @ExceptionHandler
    ResponseEntity<ProblemDetail> notFound(RiskCases.NotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "risk.case-not-found", "Dossier inconnu");
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> notOpen(RiskCases.NotOpenException e) {
        return problem(HttpStatus.CONFLICT, "risk.case-not-open", "Ce dossier est déjà tranché");
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> invalidReason(RiskCases.InvalidReasonException e) {
        return problem(HttpStatus.BAD_REQUEST, "risk.invalid-reason", "Motif de 3 à 500 caractères requis");
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> noHold(RiskCases.NoHoldException e) {
        return problem(HttpStatus.CONFLICT, "risk.no-hold", "Aucune retenue en cours sur cette boutique");
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> invalidExtension(RiskCases.InvalidExtensionException e) {
        return problem(HttpStatus.BAD_REQUEST, "risk.invalid-extension", "Durée de prolongation invalide");
    }

    @ExceptionHandler({
        InvalidFilterException.class,
        org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class
    })
    ResponseEntity<ProblemDetail> invalidFilter(Exception e) {
        return problem(HttpStatus.BAD_REQUEST, "risk.invalid-filter", "Paramètre invalide");
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String title) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        problem.setProperty("code", code);
        return ResponseEntity.status(status).body(problem);
    }
}
