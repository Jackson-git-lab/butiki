package ci.butiki.commerce.catalog;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Recherche refusée au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(assignableTypes = PublicSearchController.class)
class SearchErrors {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> invalid(SearchRequest.Invalid e) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setTitle("Recherche invalide");
        problem.setProperty("code", "search.invalid");
        problem.setProperty("fields", e.fields());
        return ResponseEntity.badRequest().cacheControl(CacheControl.noStore()).body(problem);
    }
}
