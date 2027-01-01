package ci.butiki.identity.web;

import ci.butiki.identity.admin.AdminRejectedException;
import ci.butiki.identity.mfa.MfaRejectedException;
import ci.butiki.identity.otp.OtpRejectedException;
import ci.butiki.identity.privacy.DeletionRejectedException;
import ci.butiki.identity.privacy.ExportLimitException;
import ci.butiki.identity.session.DeviceRejectedException;
import ci.butiki.identity.session.SessionRejectedException;
import ci.butiki.identity.team.TeamRejectedException;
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

    private final SessionCookies cookies;

    ApiErrors(SessionCookies cookies) {
        this.cookies = cookies;
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> sessionRejected(SessionRejectedException e) {
        var spec = switch (e.reason()) {
            case MISSING -> new Spec(HttpStatus.UNAUTHORIZED, "session.missing", "Aucune session");
            case INVALID -> new Spec(HttpStatus.UNAUTHORIZED, "session.invalid", "Session expirée ou fermée");
            case SUPERSEDED -> new Spec(HttpStatus.UNAUTHORIZED, "session.superseded", "Jeton déjà renouvelé");
            case REUSED -> new Spec(HttpStatus.UNAUTHORIZED, "session.reused", "Session fermée par sécurité");
            case ACCOUNT_SUSPENDED -> new Spec(HttpStatus.FORBIDDEN, "account.suspended", "Compte suspendu");
            case ACCOUNT_ERASING -> new Spec(HttpStatus.FORBIDDEN, "account.erasing", "Suppression du compte en cours");
            case NOT_MEMBER ->
                new Spec(HttpStatus.FORBIDDEN, "shop.not-member", "Vous ne faites pas partie de cette boutique");
        };
        ProblemDetail problem = ProblemDetail.forStatus(spec.status());
        problem.setTitle(spec.title());
        problem.setProperty("code", spec.code());
        var headers = new HttpHeaders();
        if (e.clearsCookies()) {
            cookies.clear(headers);
        }
        return ResponseEntity.status(spec.status()).headers(headers).body(problem);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> deviceRejected(DeviceRejectedException e) {
        var spec = switch (e.reason()) {
            case UNKNOWN -> new Spec(HttpStatus.NOT_FOUND, "session.unknown", "Session inconnue");
            case CURRENT ->
                new Spec(HttpStatus.CONFLICT, "session.current", "Déconnectez-vous pour fermer cet appareil");
        };
        ProblemDetail problem = ProblemDetail.forStatus(spec.status());
        problem.setTitle(spec.title());
        problem.setProperty("code", spec.code());
        return ResponseEntity.status(spec.status()).body(problem);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> otpRejected(OtpRejectedException e) {
        var spec = switch (e.reason()) {
            case INVALID_PHONE -> new Spec(HttpStatus.BAD_REQUEST, "phone.invalid", "Numéro de téléphone invalide");
            case INVALID_EMAIL -> new Spec(HttpStatus.BAD_REQUEST, "email.invalid", "Adresse e-mail invalide");
            case DISPOSABLE_EMAIL ->
                new Spec(HttpStatus.BAD_REQUEST, "email.disposable", "Adresse e-mail temporaire refusée");
            case INVALID_CODE -> new Spec(HttpStatus.BAD_REQUEST, "otp.invalid", "Code incorrect");
            case EXPIRED -> new Spec(HttpStatus.BAD_REQUEST, "otp.expired", "Code expiré ou déjà utilisé");
            case LOCKED -> new Spec(HttpStatus.TOO_MANY_REQUESTS, "otp.locked", "Trop de codes incorrects");
            case RESEND_TOO_SOON -> new Spec(HttpStatus.TOO_MANY_REQUESTS, "otp.resend-too-soon", "Code déjà envoyé");
            case TOO_MANY_REQUESTS -> new Spec(HttpStatus.TOO_MANY_REQUESTS, "otp.too-many", "Trop de demandes");
            case ACCOUNT_SUSPENDED -> new Spec(HttpStatus.FORBIDDEN, "account.suspended", "Compte suspendu");
            case ACCOUNT_ERASING -> new Spec(HttpStatus.FORBIDDEN, "account.erasing", "Suppression du compte en cours");
            case PHONE_TAKEN -> new Spec(HttpStatus.CONFLICT, "phone.taken", "Numéro déjà lié à un autre compte");
            case SMS_UNAVAILABLE ->
                new Spec(HttpStatus.SERVICE_UNAVAILABLE, "sms.unavailable", "Envoi de SMS indisponible");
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

    @ExceptionHandler
    ResponseEntity<ProblemDetail> mfaRejected(MfaRejectedException e) {
        var spec = switch (e.reason()) {
            case ALREADY_ENABLED ->
                new Spec(HttpStatus.CONFLICT, "mfa.already-enabled", "Validation en deux étapes déjà active");
            case NOT_ENABLED ->
                new Spec(HttpStatus.CONFLICT, "mfa.not-enabled", "Validation en deux étapes non activée");
            case INVALID_CODE -> new Spec(HttpStatus.BAD_REQUEST, "mfa.invalid-code", "Code incorrect");
            case SETUP_EXPIRED -> new Spec(HttpStatus.CONFLICT, "mfa.setup-expired", "Activation expirée");
            case LOCKED -> new Spec(HttpStatus.TOO_MANY_REQUESTS, "mfa.locked", "Trop de codes incorrects");
            case REAUTHENTICATION_REQUIRED ->
                new Spec(HttpStatus.FORBIDDEN, "auth.reauthentication-required", "Reconnectez-vous pour continuer");
            case MFA_REQUIRED ->
                new Spec(
                        HttpStatus.FORBIDDEN, "mfa.required", "Saisissez d'abord le code de validation en deux étapes");
            case UNAVAILABLE ->
                new Spec(HttpStatus.SERVICE_UNAVAILABLE, "mfa.unavailable", "Vérification momentanément impossible");
        };
        ProblemDetail problem = ProblemDetail.forStatus(spec.status());
        problem.setTitle(spec.title());
        problem.setProperty("code", spec.code());
        e.remainingAttempts().ifPresent(n -> problem.setProperty("remainingAttempts", n));

        var response = ResponseEntity.status(spec.status());
        e.retryAfter().ifPresent(delay -> {
            long seconds = Math.max(1, (delay.toMillis() + 999) / 1000);
            response.header(HttpHeaders.RETRY_AFTER, Long.toString(seconds));
            problem.setProperty("retryAfterSeconds", seconds);
        });
        return response.body(problem);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> exportLimit(ExportLimitException e) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.TOO_MANY_REQUESTS);
        problem.setTitle("Trop d'exports aujourd'hui");
        problem.setProperty("code", "privacy.export-limit");
        // Arrondi au-dessus : « Retry-After: 0 » inviterait à réessayer tout de suite.
        long seconds = Math.max(1, (e.retryAfter().toMillis() + 999) / 1000);
        problem.setProperty("retryAfterSeconds", seconds);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(seconds))
                .body(problem);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> adminRejected(AdminRejectedException e) {
        var spec = switch (e.reason()) {
            case INVALID_ROLE -> new Spec(HttpStatus.BAD_REQUEST, "role.invalid", "Rôle de plateforme inconnu");
            case ACCOUNT_NOT_FOUND -> new Spec(HttpStatus.NOT_FOUND, "account.not-found", "Compte introuvable");
            case SELF_CHANGE ->
                new Spec(HttpStatus.FORBIDDEN, "admin.self-change", "Vous ne pouvez pas changer votre propre rôle");
            case LAST_ADMIN ->
                new Spec(HttpStatus.CONFLICT, "admin.last-admin", "Le dernier administrateur ne peut pas être retiré");
            case INVALID_REASON ->
                new Spec(HttpStatus.BAD_REQUEST, "role.reason-invalid", "Motif de 3 à 500 caractères obligatoire");
            case ACCOUNT_NOT_ACTIVE ->
                new Spec(HttpStatus.CONFLICT, "account.not-active", "Ce compte ne peut pas recevoir de rôle");
            case INVALID_EMAIL -> new Spec(HttpStatus.BAD_REQUEST, "email.invalid", "Adresse e-mail invalide");
            case SEARCH_LIMIT ->
                new Spec(HttpStatus.TOO_MANY_REQUESTS, "admin.search-limit", "Trop de recherches, réessayez plus tard");
        };
        ProblemDetail problem = ProblemDetail.forStatus(spec.status());
        problem.setTitle(spec.title());
        problem.setProperty("code", spec.code());
        var response = ResponseEntity.status(spec.status());
        e.retryAfter().ifPresent(delay -> {
            long seconds = Math.max(1, delay.toSeconds());
            response.header(HttpHeaders.RETRY_AFTER, Long.toString(seconds));
            problem.setProperty("retryAfterSeconds", seconds);
        });
        return response.body(problem);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> deletionRejected(DeletionRejectedException e) {
        var spec = switch (e.reason()) {
            case UNAVAILABLE ->
                new Spec(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "privacy.deletion-unavailable",
                        "Suppression des comptes indisponible");
            case PLATFORM_ROLE ->
                new Spec(HttpStatus.CONFLICT, "privacy.platform-role", "Retirez d'abord le rôle de l'équipe Butiki");
            case ALREADY_REQUESTED ->
                new Spec(HttpStatus.CONFLICT, "privacy.already-requested", "Une suppression est déjà demandée");
            case STARTED -> new Spec(HttpStatus.CONFLICT, "privacy.deletion-started", "La suppression a déjà commencé");
            case UNKNOWN_LINK -> new Spec(HttpStatus.NOT_FOUND, "privacy.unknown-link", "Lien inconnu");
        };
        ProblemDetail problem = ProblemDetail.forStatus(spec.status());
        problem.setTitle(spec.title());
        problem.setProperty("code", spec.code());
        return ResponseEntity.status(spec.status()).body(problem);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> teamRejected(TeamRejectedException e) {
        var spec = switch (e.reason()) {
            case NOT_OWNER -> new Spec(HttpStatus.FORBIDDEN, "auth.forbidden", "Réservé au propriétaire");
            case INVALID_CONTACT ->
                new Spec(HttpStatus.BAD_REQUEST, "team.contact-invalid", "Adresse e-mail ou numéro invalide");
            case INVALID_NAME -> new Spec(HttpStatus.BAD_REQUEST, "team.name-invalid", "Nom invalide");
            case LIMIT_REACHED ->
                new Spec(HttpStatus.CONFLICT, "team.limit-reached", "Nombre d'employés de l'offre atteint");
            case ALREADY_INVITED ->
                new Spec(HttpStatus.CONFLICT, "team.already-invited", "Une invitation est déjà en attente");
            case ALREADY_MEMBER ->
                new Spec(HttpStatus.CONFLICT, "team.already-member", "Cette personne est déjà dans la boutique");
            case OWNER -> new Spec(HttpStatus.CONFLICT, "team.owner", "Le propriétaire ne peut pas être retiré");
            case UNKNOWN_MEMBER -> new Spec(HttpStatus.NOT_FOUND, "team.unknown-member", "Employé inconnu");
            case UNKNOWN_INVITATION -> new Spec(HttpStatus.NOT_FOUND, "invitation.unknown", "Invitation introuvable");
            case WRONG_ACCOUNT ->
                new Spec(HttpStatus.FORBIDDEN, "invitation.wrong-account", "Invitation destinée à un autre contact");
            case ACCOUNT_SUSPENDED -> new Spec(HttpStatus.FORBIDDEN, "account.suspended", "Compte suspendu");
            case TOO_MANY -> new Spec(HttpStatus.TOO_MANY_REQUESTS, "team.too-many", "Trop de demandes");
            case RESEND_TOO_SOON ->
                new Spec(HttpStatus.TOO_MANY_REQUESTS, "team.resend-too-soon", "Invitation déjà envoyée");
            case RESEND_LIMIT ->
                new Spec(HttpStatus.TOO_MANY_REQUESTS, "team.resend-limit", "Trop de renvois de cette invitation");
        };
        ProblemDetail problem = ProblemDetail.forStatus(spec.status());
        problem.setTitle(spec.title());
        problem.setProperty("code", spec.code());
        var response = ResponseEntity.status(spec.status());
        e.retryAfter().ifPresent(delay -> {
            long seconds = Math.max(1, (delay.toMillis() + 999) / 1000);
            response.header(HttpHeaders.RETRY_AFTER, Long.toString(seconds));
            problem.setProperty("retryAfterSeconds", seconds);
        });
        return response.body(problem);
    }

    private record Spec(HttpStatus status, String code, String title) {}
}
