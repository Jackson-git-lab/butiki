package ci.butiki.commerce.media;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(assignableTypes = MediaController.class)
class MediaErrors {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> rejected(MediaRejectedException e) {
        var spec = switch (e.reason()) {
            case UNSUPPORTED_TYPE ->
                new Spec(HttpStatus.BAD_REQUEST, "media.unsupported-type", "JPEG, PNG ou WebP uniquement");
            case TOO_LARGE -> new Spec(HttpStatus.BAD_REQUEST, "media.too-large", "Image trop lourde");
            case NOT_UPLOADED -> new Spec(HttpStatus.CONFLICT, "media.not-uploaded", "Fichier non reçu");
            case NOT_FOUND -> new Spec(HttpStatus.NOT_FOUND, "media.not-found", "Média introuvable");
            case SHOP_CLOSED -> new Spec(HttpStatus.CONFLICT, "shop.closed", "Boutique fermée");
        };
        ProblemDetail problem = ProblemDetail.forStatus(spec.status());
        problem.setTitle(spec.title());
        problem.setProperty("code", spec.code());
        return ResponseEntity.status(spec.status()).body(problem);
    }

    private record Spec(HttpStatus status, String code, String title) {}
}
