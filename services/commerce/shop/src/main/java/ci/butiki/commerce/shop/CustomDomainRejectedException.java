package ci.butiki.commerce.shop;

import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** Demande sur un domaine refusée, au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
class CustomDomainRejectedException extends ErrorResponseException {

    private CustomDomainRejectedException(HttpStatus status, String code, String title) {
        super(status, problem(status, code, title), null);
    }

    static CustomDomainRejectedException invalid() {
        return new CustomDomainRejectedException(HttpStatus.BAD_REQUEST, "domain.invalid", "Domaine refusé");
    }

    static CustomDomainRejectedException alreadyAdded() {
        return new CustomDomainRejectedException(HttpStatus.CONFLICT, "domain.already-added", "Domaine déjà saisi");
    }

    static CustomDomainRejectedException limitReached() {
        return new CustomDomainRejectedException(
                HttpStatus.CONFLICT, "domain.limit-reached", "Nombre maximal de domaines atteint");
    }

    static CustomDomainRejectedException notServed() {
        return new CustomDomainRejectedException(
                HttpStatus.CONFLICT, "domain.not-active", "Le domaine n'est pas encore actif");
    }

    static CustomDomainRejectedException unknown() {
        return new CustomDomainRejectedException(HttpStatus.NOT_FOUND, "domain.unknown", "Domaine inconnu");
    }

    static CustomDomainRejectedException featureUnavailable() {
        return new CustomDomainRejectedException(
                HttpStatus.FORBIDDEN,
                "plan.feature-unavailable",
                "Le domaine personnalisé n'est pas inclus dans l'offre de la boutique");
    }

    static CustomDomainRejectedException tooManyChecks(Duration retryAfter) {
        var refusal = new CustomDomainRejectedException(
                HttpStatus.TOO_MANY_REQUESTS, "domain.check-too-often", "Trop de contrôles demandés");
        refusal.getHeaders().set(HttpHeaders.RETRY_AFTER, Long.toString(retryAfter.toSeconds()));
        refusal.getHeaders().setCacheControl(CacheControl.noStore());
        return refusal;
    }

    private static ProblemDetail problem(HttpStatus status, String code, String title) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        problem.setProperty("code", code);
        return problem;
    }
}
