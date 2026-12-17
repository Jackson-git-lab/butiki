package ci.butiki.commerce.subscriptions;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(
        assignableTypes = {SubscriptionController.class, PublicPlanController.class, ManualPeriodController.class})
class SubscriptionErrors {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> rejected(SubscriptionRejectedException e) {
        var spec = switch (e.reason()) {
            case NOT_FOUND -> new Spec(HttpStatus.NOT_FOUND, "subscription.not-found", "Abonnement introuvable");
            case INVALID_COUNTRY -> new Spec(HttpStatus.BAD_REQUEST, "plans.country-invalid", "Pays inconnu");
            case INVALID_MANUAL_PERIOD ->
                new Spec(HttpStatus.BAD_REQUEST, "subscription.manual-period-invalid", "Période hors ligne invalide");
            case CLOSED -> new Spec(HttpStatus.CONFLICT, "subscription.closed", "Boutique fermée");
        };
        ProblemDetail problem = ProblemDetail.forStatus(spec.status());
        problem.setTitle(spec.title());
        problem.setProperty("code", spec.code());
        return ResponseEntity.status(spec.status()).body(problem);
    }

    private record Spec(HttpStatus status, String code, String title) {}
}
