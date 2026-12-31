package ci.butiki.commerce.export;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** Export refusé, au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
public class ExportRejectedException extends ErrorResponseException {

    private ExportRejectedException(HttpStatus status, String code, String title) {
        super(status, problem(status, code, title), null);
    }

    public static ExportRejectedException invalidPeriod() {
        return new ExportRejectedException(HttpStatus.BAD_REQUEST, "export.invalid-period", "Période invalide");
    }

    public static ExportRejectedException tooLarge() {
        return new ExportRejectedException(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "export.too-large",
                "Trop de lignes sur cette période : choisissez une période plus courte");
    }

    public static ExportRejectedException featureUnavailable() {
        return new ExportRejectedException(
                HttpStatus.FORBIDDEN,
                "plan.feature-unavailable",
                "L'export comptable n'est pas inclus dans l'offre de la boutique");
    }

    private static ProblemDetail problem(HttpStatus status, String code, String title) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        problem.setProperty("code", code);
        return problem;
    }
}
