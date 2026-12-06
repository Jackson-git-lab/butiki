package ci.butiki.identity.web;

import ci.butiki.identity.otp.OtpRejectedException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Refus métier au format RFC 9457. Le champ {@code code} est stable : les applications front le traduisent, elles ne
 * s'appuient jamais sur le texte.
 */
@RestControllerAdvice
class ApiErrors {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> otpRejected(OtpRejectedException e) {
        var spec = switch (e.reason()) {
            case INVALID_PHONE -> new Spec(HttpStatus.BAD_REQUEST, "phone.invalid", "Numéro de téléphone invalide");
            case INVALID_CODE -> new Spec(HttpStatus.BAD_REQUEST, "otp.invalid", "Code incorrect");
            case EXPIRED -> new Spec(HttpStatus.BAD_REQUEST, "otp.expired", "Code expiré ou déjà utilisé");
            case LOCKED -> new Spec(HttpStatus.TOO_MANY_REQUESTS, "otp.locked", "Trop de codes incorrects");
            case RESEND_TOO_SOON -> new Spec(HttpStatus.TOO_MANY_REQUESTS, "otp.resend-too-soon", "Code déjà envoyé");
            case TOO_MANY_REQUESTS -> new Spec(HttpStatus.TOO_MANY_REQUESTS, "otp.too-many", "Trop de demandes");
            case ACCOUNT_SUSPENDED -> new Spec(HttpStatus.FORBIDDEN, "account.suspended", "Compte suspendu");
        };
        ProblemDetail problem = ProblemDetail.forStatus(spec.status());
        problem.setTitle(spec.title());
        problem.setProperty("code", spec.code());
        e.remainingAttempts().ifPresent(n -> problem.setProperty("remainingAttempts", n));

        var response = ResponseEntity.status(spec.status());
        e.retryAfter().ifPresent(delay -> {
            // Arrondi au-dessus : « Retry-After: 0 » inviterait à réessayer tout de suite.
            long seconds = Math.max(1, (delay.toMillis() + 999) / 1000);
            response.header(HttpHeaders.RETRY_AFTER, Long.toString(seconds));
            problem.setProperty("retryAfterSeconds", seconds);
        });
        return response.body(problem);
    }

    private record Spec(HttpStatus status, String code, String title) {}
}
