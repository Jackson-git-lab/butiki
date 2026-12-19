package ci.butiki.commerce.orders;

import java.util.List;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(assignableTypes = PromoCodeController.class)
@org.springframework.core.annotation.Order(Ordered.HIGHEST_PRECEDENCE)
class PromoCodeErrors {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> rejected(PromoCodeRejectedException e) {
        var spec = switch (e.reason()) {
            case INVALID -> new Spec(HttpStatus.BAD_REQUEST, "promo.invalid", "Code promo invalide");
            case CODE_TAKEN -> new Spec(HttpStatus.CONFLICT, "promo.code-taken", "Ce code existe déjà");
            case IN_USE -> new Spec(HttpStatus.CONFLICT, "promo.in-use", "Ce code a déjà servi");
            case CONFLICT -> new Spec(HttpStatus.CONFLICT, "promo.conflict", "Code modifié entre-temps");
            case NOT_FOUND -> new Spec(HttpStatus.NOT_FOUND, "promo.not-found", "Code promo introuvable");
        };
        ProblemDetail problem = ProblemDetail.forStatus(spec.status());
        problem.setTitle(spec.title());
        problem.setProperty("code", spec.code());
        if (!e.fields().isEmpty()) {
            problem.setProperty("fields", e.fields());
        }
        return ResponseEntity.status(spec.status()).body(problem);
    }

    /** Deux modifications simultanées : la seconde est refusée plutôt que d'écraser la première. */
    @ExceptionHandler
    ResponseEntity<ProblemDetail> concurrent(ObjectOptimisticLockingFailureException e) {
        return rejected(new PromoCodeRejectedException(PromoCodeRejectedException.Reason.CONFLICT));
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> unreadable(HttpMessageNotReadableException e) {
        return rejected(new PromoCodeRejectedException(PromoCodeRejectedException.Reason.INVALID, List.of("body")));
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> badPath(MethodArgumentTypeMismatchException e) {
        return rejected(new PromoCodeRejectedException(PromoCodeRejectedException.Reason.NOT_FOUND));
    }

    private record Spec(HttpStatus status, String code, String title) {}
}
