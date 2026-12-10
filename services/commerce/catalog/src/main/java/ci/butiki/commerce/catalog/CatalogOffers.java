package ci.butiki.commerce.catalog;

import ci.butiki.commerce.tenancy.ShopContext;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lecture directe en base, sans le cache : le panier et les commandes ont besoin du stock exact. */
@Service
class CatalogOffers implements ProductOffers {

    private final ProductRepository products;

    CatalogOffers(ProductRepository products) {
        this.products = products;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Offer> offers(Collection<UUID> productIds) {
        UUID shopId = ShopContext.require();
        var offers = new LinkedHashMap<UUID, Offer>();
        if (productIds.isEmpty()) {
            return offers;
        }
        var ids = productIds.stream()
                .distinct()
                .map(id -> new ShopScopedId(shopId, id))
                .toList();
        for (Product p : products.findAllById(ids)) {
            if (p.getStatus() == ProductStatus.ACTIVE) {
                offers.put(p.getId(), offer(p));
            }
        }
        return offers;
    }

    static Offer offer(Product p) {
        var images = p.getImages();
        return new Offer(
                p.getId(),
                p.getName(),
                images.isEmpty() ? null : images.getFirst().url(),
                p.getPriceAmount(),
                p.getCurrency(),
                p.getStockQuantity(),
                p.getVariants().stream()
                        .map(v -> new VariantOffer(
                                v.getId(),
                                String.join(" / ", v.getOptions().values()),
                                v.getPriceAmount() == null ? p.getPriceAmount() : v.getPriceAmount(),
                                v.getStockQuantity()))
                        .toList());
    }
}
