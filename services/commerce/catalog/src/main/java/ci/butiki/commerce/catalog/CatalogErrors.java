package ci.butiki.commerce.catalog;

import ci.butiki.commerce.tenancy.UnknownShopException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Refus au format RFC 9457 ; le front traduit le {@code code}, jamais le texte. */
@RestControllerAdvice(assignableTypes = {ProductController.class, ProductImportController.class})
class CatalogErrors {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> rejected(CatalogRejectedException e) {
        var spec = switch (e.reason()) {
            case INVALID_PRODUCT -> new Spec(HttpStatus.BAD_REQUEST, "product.invalid", "Produit invalide");
            case INVALID_CATEGORY -> new Spec(HttpStatus.BAD_REQUEST, "category.invalid", "Catégorie invalide");
            case UNKNOWN_CATEGORY -> new Spec(HttpStatus.BAD_REQUEST, "category.unknown", "Catégorie inconnue");
            case CATEGORY_EXISTS -> new Spec(HttpStatus.CONFLICT, "category.exists", "Catégorie déjà existante");
            case QUOTA_REACHED ->
                new Spec(HttpStatus.CONFLICT, "catalog.quota-reached", "Nombre maximal de produits atteint");
            case CONFLICT -> new Spec(HttpStatus.CONFLICT, "product.conflict", "Produit modifié entre-temps");
            case NOT_FOUND -> new Spec(HttpStatus.NOT_FOUND, "catalog.not-found", "Produit ou catégorie introuvable");
            case PRODUCT_REMOVED -> new Spec(HttpStatus.CONFLICT, "product.removed", "Produit retiré par Butiki");
        };
        return problem(spec, e);
    }

    /** Import refusé en bloc : fichier illisible, trop gros, offre sans import, plafond de produits. */
    @ExceptionHandler
    ResponseEntity<ProblemDetail> importRejected(ImportRejectedException e) {
        ProblemDetail problem = ProblemDetail.forStatus(e.status());
        problem.setTitle(e.getMessage());
        problem.setProperty("code", e.code());
        e.properties().forEach(problem::setProperty);
        return ResponseEntity.status(e.status()).body(problem);
    }

    /** Deux modifications simultanées du même produit : la seconde est refusée plutôt que d'écraser la première. */
    @ExceptionHandler
    ResponseEntity<ProblemDetail> concurrent(ObjectOptimisticLockingFailureException e) {
        return problem(
                new Spec(HttpStatus.CONFLICT, "product.conflict", "Produit modifié entre-temps"),
                new CatalogRejectedException(CatalogRejectedException.Reason.CONFLICT));
    }

    /** La boutique du jeton n'existe pas : sans pays, aucune devise n'est inventée. */
    @ExceptionHandler
    ResponseEntity<ProblemDetail> unknownShop(UnknownShopException e) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        problem.setTitle("Boutique introuvable");
        problem.setProperty("code", "shop.not-found");
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
    }

    private static ResponseEntity<ProblemDetail> problem(Spec spec, CatalogRejectedException e) {
        ProblemDetail problem = ProblemDetail.forStatus(spec.status());
        problem.setTitle(spec.title());
        problem.setProperty("code", spec.code());
        if (!e.fields().isEmpty()) {
            problem.setProperty("fields", e.fields());
        }
        return ResponseEntity.status(spec.status()).body(problem);
    }

    private record Spec(HttpStatus status, String code, String title) {}
}
