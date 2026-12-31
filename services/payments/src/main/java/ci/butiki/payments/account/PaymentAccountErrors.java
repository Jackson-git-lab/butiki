package ci.butiki.payments.account;

import ci.butiki.payments.jeko.JekoException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(assignableTypes = {PaymentAccountController.class, PayoutNumberController.class})
class PaymentAccountErrors {

    private static final Logger LOG = LoggerFactory.getLogger(PaymentAccountErrors.class);

    @ExceptionHandler
    ResponseEntity<ProblemDetail> rejected(AccountRejectedException e) {
        ResponseEntity<ProblemDetail> response = switch (e.reason()) {
            case INVALID -> problem(HttpStatus.BAD_REQUEST, "payment-account.invalid", "Champs manquants ou invalides");
            case COUNTRY_UNAVAILABLE ->
                problem(
                        HttpStatus.CONFLICT,
                        "payment-account.country-unavailable",
                        "Paiement en ligne pas encore disponible dans ce pays");
            case UNAVAILABLE -> unavailable();
            case EXISTING_JEKO_ACCOUNT ->
                problem(
                        HttpStatus.CONFLICT,
                        "payment-account.jeko-account-exists",
                        "Ce numéro a déjà un compte Jèko : contactez le support");
            case ALREADY_ACTIVE -> problem(HttpStatus.CONFLICT, "payment-account.already-active", "Compte déjà actif");
            case INCOMPLETE -> problem(HttpStatus.CONFLICT, "payment-account.incomplete", "Formulaire à compléter");
            case BUSY -> problem(HttpStatus.CONFLICT, "payment-account.busy", "Demande déjà en cours");
            case NOT_READY -> problem(HttpStatus.CONFLICT, "payment-account.not-ready", "Compte pas encore actif");
            case SAME_NUMBER ->
                problem(HttpStatus.CONFLICT, "payment-account.same-number", "C'est déjà le numéro des reversements");
            case NO_CHANGE ->
                problem(HttpStatus.CONFLICT, "payment-account.no-number-change", "Aucun changement en cours");
            case CHANGED_RECENTLY ->
                problem(
                        HttpStatus.CONFLICT,
                        "payment-account.number-changed-recently",
                        "Un seul changement de numéro par semaine");
            case CLOSED -> problem(HttpStatus.CONFLICT, "payment-account.closed", "Boutique fermée");
            case NUMBER_CODE_REQUIRED ->
                problem(
                        HttpStatus.CONFLICT,
                        "payment-account.number-code-required",
                        "Confirmez le nouveau numéro avec le code envoyé à ce numéro");
            case LOGIN_TOO_OLD ->
                problem(HttpStatus.FORBIDDEN, "auth.reauthentication-required", "Reconnectez-vous pour continuer");
        };
        if (!e.fields().isEmpty()) {
            response.getBody().setProperty("fields", e.fields());
        }
        return response;
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> jeko(JekoException e) {
        // Clé société refusée : erreur de configuration, pas une demande à corriger.
        if (e.outcome() != JekoException.Outcome.REJECTED || e.status() == 401 || e.status() == 403) {
            LOG.warn("Inscription interrompue : {}", e.getMessage());
            return unavailable();
        }
        var response = problem(HttpStatus.UNPROCESSABLE_CONTENT, "payment-account.rejected", "Demande refusée");
        response.getBody().setProperty("reason", e.errorId());
        return response;
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> commerce(ShopLookup.UnavailableException e) {
        LOG.warn("Boutique illisible : {}", e.getMessage());
        return unavailable();
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> identity(IdentityOtp.RejectedException e) {
        var response = problem(HttpStatus.valueOf(e.status()), e.code(), "Code ou numéro refusé");
        if (e.retryAfterSeconds() != null) {
            response.getBody().setProperty("retryAfterSeconds", e.retryAfterSeconds());
        }
        return response;
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> identity(IdentityOtp.UnavailableException e) {
        LOG.warn("Code de confirmation impossible : {}", e.getMessage());
        return unavailable();
    }

    /** Sans le détail de l'erreur de lecture : il répète des valeurs du formulaire, et Spring le journaliserait. */
    @ExceptionHandler
    ResponseEntity<ProblemDetail> unreadable(HttpMessageNotReadableException e) {
        return problem(HttpStatus.BAD_REQUEST, "payment-account.invalid", "Demande illisible");
    }

    private static ResponseEntity<ProblemDetail> unavailable() {
        return problem(
                HttpStatus.SERVICE_UNAVAILABLE,
                "payment-account.unavailable",
                "Paiement en ligne momentanément indisponible");
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String title) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        problem.setProperty("code", code);
        return ResponseEntity.status(status).body(problem);
    }
}
