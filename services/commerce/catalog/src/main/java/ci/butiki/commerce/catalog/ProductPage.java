package ci.butiki.commerce.catalog;

import java.util.List;
import org.springframework.data.domain.Page;

/** Une page de produits : le contrat de l'API ne dépend pas de la classe Page de Spring. */
record ProductPage(List<ProductResponse> items, int page, int size, long totalItems, int totalPages) {

    static ProductPage of(Page<Product> page) {
        return new ProductPage(
                page.getContent().stream().map(ProductResponse::of).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
