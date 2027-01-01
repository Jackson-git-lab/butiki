package ci.butiki.commerce.catalog;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(assignableTypes = {PublicReportController.class, AdminReportController.class})
class ReportErrors {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> rejected(ReportRejectedException e) {
        return switch (e.reason()) {
            case INVALID_REPORT -> problem(HttpStatus.BAD_REQUEST, "report.invalid", "Signalement invalide");
            case INVALID_DECISION ->
                problem(HttpStatus.BAD_REQUEST, "report.decision-invalid", "Décision ou motif invalide");
            case NOT_FOUND -> problem(HttpStatus.NOT_FOUND, "report.not-found", "Introuvable");
            case ALREADY_DECIDED -> problem(HttpStatus.CONFLICT, "report.already-decided", "Signalement déjà traité");
            case NOT_REMOVED -> problem(HttpStatus.CONFLICT, "product.not-removed", "Produit pas retiré");
        };
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String title) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        problem.setProperty("code", code);
        return ResponseEntity.status(status).body(problem);
    }
}
