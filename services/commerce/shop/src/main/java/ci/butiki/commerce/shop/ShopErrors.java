package ci.butiki.commerce.shop;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice
class ShopErrors {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> rejected(ShopRejectedException e) {
        var spec = switch (e.reason()) {
            case INCOMPLETE ->
                new Spec(HttpStatus.BAD_REQUEST, "shop.incomplete", "Catégorie, modèle ou pays manquant");
            case INVALID_NAME -> new Spec(HttpStatus.BAD_REQUEST, "shop.name-invalid", "Nom de boutique invalide");
            case INVALID_COLOR -> new Spec(HttpStatus.BAD_REQUEST, "shop.color-invalid", "Couleur invalide");
            case INVALID_SLUG -> new Spec(HttpStatus.BAD_REQUEST, "slug.invalid", "Adresse invalide");
            case RESERVED_SLUG -> new Spec(HttpStatus.BAD_REQUEST, "slug.reserved", "Adresse réservée");
            case SLUG_TAKEN -> new Spec(HttpStatus.CONFLICT, "slug.taken", "Adresse déjà prise");
            case LIMIT_REACHED ->
                new Spec(HttpStatus.CONFLICT, "shop.limit-reached", "Nombre maximal de boutiques atteint");
            case INVALID_LEGAL ->
                new Spec(HttpStatus.BAD_REQUEST, "legal.invalid", "Informations légales incomplètes ou invalides");
            case UNAVAILABLE_COUNTRY ->
                new Spec(HttpStatus.BAD_REQUEST, "shop.country-unavailable", "Pays indisponible");
            case INVALID_THEME -> new Spec(HttpStatus.BAD_REQUEST, "theme.invalid", "Apparence invalide");
            case LEGAL_INCOMPLETE ->
                new Spec(HttpStatus.CONFLICT, "shop.legal-incomplete", "Informations légales à compléter");
            case NOT_PUBLISHABLE ->
                new Spec(HttpStatus.CONFLICT, "shop.not-publishable", "Boutique suspendue ou fermée");
            case SUBSCRIPTION_REQUIRED ->
                new Spec(HttpStatus.CONFLICT, "shop.subscription-required", "Abonnement actif requis pour publier");
            case INVALID_MODERATION_REASON ->
                new Spec(
                        HttpStatus.BAD_REQUEST, "shop.moderation-reason-invalid", "Motif de 3 à 500 caractères requis");
            case MODERATION_NOT_ALLOWED ->
                new Spec(HttpStatus.CONFLICT, "shop.moderation-not-allowed", "Action impossible depuis ce statut");
            case INVALID_FILTER -> new Spec(HttpStatus.BAD_REQUEST, "shop.invalid-filter", "Filtre ou action invalide");
            case CLOSED -> new Spec(HttpStatus.CONFLICT, "shop.closed", "Boutique fermée");
            case NAME_MISMATCH ->
                new Spec(HttpStatus.BAD_REQUEST, "shop.name-mismatch", "Nom différent de celui de la boutique");
            case ORDERS_IN_PROGRESS ->
                new Spec(HttpStatus.CONFLICT, "shop.orders-in-progress", "Des commandes sont en cours");
            case NOT_REOPENABLE -> new Spec(HttpStatus.CONFLICT, "shop.not-reopenable", "Réouverture impossible");
            case INVALID_AD -> new Spec(HttpStatus.BAD_REQUEST, "ad.invalid", "Publicité invalide");
            case AD_LIMIT -> new Spec(HttpStatus.CONFLICT, "ad.limit-reached", "Nombre maximal atteint");
            case AD_CONFLICT -> new Spec(HttpStatus.CONFLICT, "ad.conflict", "Publicité modifiée entre-temps");
            case AD_NOT_FOUND -> new Spec(HttpStatus.NOT_FOUND, "ad.not-found", "Publicité introuvable");
            case VERIFICATION_NOT_ALLOWED ->
                new Spec(HttpStatus.CONFLICT, "shop.verification-not-allowed", "Décision impossible sur ce badge");
        };
        ProblemDetail problem = ProblemDetail.forStatus(spec.status());
        problem.setTitle(spec.title());
        problem.setProperty("code", spec.code());
        if (!e.fields().isEmpty()) {
            problem.setProperty("fields", e.fields());
        }
        return ResponseEntity.status(spec.status()).body(problem);
    }

    @ExceptionHandler
    ResponseEntity<Void> notFound(ShopSettings.ShopNotFoundException e) {
        return ResponseEntity.notFound().build();
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> teamRefused(TeamInvitationException e) {
        ProblemDetail problem = ProblemDetail.forStatus(e.status());
        problem.setTitle(e.title());
        problem.setProperty("code", e.code());
        var response = ResponseEntity.status(e.status());
        e.retryAfterSeconds().ifPresent(seconds -> {
            response.header(HttpHeaders.RETRY_AFTER, Long.toString(seconds));
            problem.setProperty("retryAfterSeconds", seconds);
        });
        return response.body(problem);
    }

    private record Spec(HttpStatus status, String code, String title) {}
}
