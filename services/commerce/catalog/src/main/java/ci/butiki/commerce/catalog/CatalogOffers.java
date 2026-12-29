package ci.butiki.commerce.catalog;

import ci.butiki.commerce.tenancy.ShopContext;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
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
        for (Product p : products.findAllById(ids(shopId, productIds))) {
            if (p.getStatus() == ProductStatus.ACTIVE) {
                offers.put(p.getId(), offer(p));
            }
        }
        return offers;
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> existing(Collection<UUID> productIds) {
        UUID shopId = ShopContext.require();
        if (productIds.isEmpty()) {
            return Set.of();
        }
        return products.findAllById(ids(shopId, productIds)).stream()
                .map(Product::getId)
                .collect(Collectors.toSet());
    }

    private static List<ShopScopedId> ids(UUID shopId, Collection<UUID> productIds) {
        return productIds.stream()
                .distinct()
                .map(id -> new ShopScopedId(shopId, id))
                .toList();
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
