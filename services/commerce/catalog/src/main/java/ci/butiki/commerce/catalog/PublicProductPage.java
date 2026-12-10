package ci.butiki.commerce.catalog;

import java.util.List;
import org.springframework.data.domain.Page;

record PublicProductPage(List<PublicProduct> items, int page, int size, long totalItems, int totalPages) {

    static PublicProductPage of(Page<Product> page) {
        return new PublicProductPage(
                page.getContent().stream().map(PublicProduct::of).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
