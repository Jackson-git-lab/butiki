package ci.butiki.commerce.orders;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(
        assignableTypes = {DeliveryController.class, PickupPointController.class, PublicCartController.class})
class DeliveryErrors {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> rejected(DeliveryRejectedException e) {
        var spec = switch (e.reason()) {
            case INVALID -> new Spec(HttpStatus.BAD_REQUEST, "delivery.invalid", "Zone ou options invalides");
            case AREA_TAKEN -> new Spec(HttpStatus.CONFLICT, "delivery.area-taken", "Commune déjà dans une autre zone");
            case ZONE_NOT_FOUND -> new Spec(HttpStatus.NOT_FOUND, "delivery.zone-not-found", "Zone introuvable");
            case TOO_MANY_ZONES ->
                new Spec(HttpStatus.CONFLICT, "delivery.too-many-zones", "Nombre maximal de zones atteint");
            case UNKNOWN_AREA ->
                new Spec(HttpStatus.BAD_REQUEST, "delivery.unknown-area", "Commune non livrée par la boutique");
            case PICKUP_UNAVAILABLE ->
                new Spec(HttpStatus.BAD_REQUEST, "delivery.pickup-unavailable", "Retrait à la boutique non proposé");
            case PICKUP_POINT_NOT_FOUND ->
                new Spec(HttpStatus.NOT_FOUND, "delivery.pickup-point-not-found", "Point de retrait introuvable");
            case TOO_MANY_PICKUP_POINTS ->
                new Spec(
                        HttpStatus.CONFLICT,
                        "delivery.too-many-pickup-points",
                        "Nombre maximal de points de retrait atteint");
            case PICKUP_POINT_REQUIRED ->
                new Spec(HttpStatus.CONFLICT, "delivery.pickup-point-required", "Choisissez un point de retrait");
            case PICKUP_POINT_UNAVAILABLE ->
                new Spec(
                        HttpStatus.CONFLICT,
                        "delivery.pickup-point-unavailable",
                        "Ce point de retrait n'est plus proposé");
            case NOT_IN_PLAN ->
                new Spec(HttpStatus.FORBIDDEN, "plan.feature-unavailable", "Fonction non comprise dans l'offre");
            case CONFLICT -> new Spec(HttpStatus.CONFLICT, "delivery.conflict", "Réglages modifiés entre-temps");
        };
        ProblemDetail problem = ProblemDetail.forStatus(spec.status());
        problem.setTitle(spec.title());
        problem.setProperty("code", spec.code());
        if (!e.details().isEmpty()) {
            problem.setProperty(
                    e.reason() == DeliveryRejectedException.Reason.AREA_TAKEN ? "areas" : "fields", e.details());
        }
        return ResponseEntity.status(spec.status()).body(problem);
    }

    /** Deux enregistrements simultanés : le second est refusé plutôt que d'écraser le premier. */
    @ExceptionHandler
    ResponseEntity<ProblemDetail> concurrent(ObjectOptimisticLockingFailureException e) {
        return rejected(new DeliveryRejectedException(DeliveryRejectedException.Reason.CONFLICT));
    }

    /** Deux zones enregistrées en même temps avec la même commune : la contrainte de la base tranche. */
    @ExceptionHandler
    ResponseEntity<ProblemDetail> duplicate(DataIntegrityViolationException e) {
        return rejected(new DeliveryRejectedException(DeliveryRejectedException.Reason.AREA_TAKEN));
    }

    private record Spec(HttpStatus status, String code, String title) {}
}
