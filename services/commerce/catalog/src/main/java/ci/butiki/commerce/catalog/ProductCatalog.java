package ci.butiki.commerce.catalog;

import ci.butiki.commerce.catalog.CatalogRejectedException.Reason;
import ci.butiki.commerce.tenancy.CatalogUsage;
import ci.butiki.commerce.tenancy.MediaAddresses;
import ci.butiki.commerce.tenancy.PlanLimits;
import ci.butiki.commerce.tenancy.ShopContext;
import java.time.Clock;
import java.util.Arrays;
import java.util.Currency;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Produits et catégories de la boutique courante. Chaque changement de produit écrit l'événement
 * {@value #PRODUCT_CHANGED} dans l'outbox, dans la même transaction : le cache de la vitrine et la recherche
 * s'en serviront pour se mettre à jour.
 */
@Service
class ProductCatalog implements CatalogUsage {

    static final String PRODUCT_CHANGED = "commerce.product.changed";
    static final int MAX_PAGE_SIZE = 100;
    private static final Set<ProductStatus> COUNTED = EnumSet.of(ProductStatus.DRAFT, ProductStatus.ACTIVE);

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final OutboxEventRepository outbox;
    private final CatalogProperties properties;
    private final PlanLimits limits;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final MediaAddresses media;

    ProductCatalog(
            ProductRepository products,
            CategoryRepository categories,
            OutboxEventRepository outbox,
            CatalogProperties properties,
            PlanLimits limits,
            Clock clock,
            ApplicationEventPublisher events,
            MediaAddresses media) {
        this.media = media;
        this.events = events;
        this.products = products;
        this.categories = categories;
        this.outbox = outbox;
        this.properties = properties;
        this.limits = limits;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    Page<Product> search(String query, ProductStatus status, UUID categoryId, int page, int size) {
        Set<ProductStatus> statuses = status == null ? COUNTED : EnumSet.of(status);
        String search = query == null || query.isBlank()
                ? null
                : "%" + query.strip().toLowerCase(Locale.ROOT).replace("%", "").replace("_", "") + "%";
        var pageable = PageRequest.of(
                Math.max(page, 0),
                Math.clamp(size, 1, MAX_PAGE_SIZE),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        // Seuls les filtres donnés entrent dans la requête : pas de « :param is null », que PostgreSQL type mal.
        Specification<Product> spec = (root, q, cb) -> root.get("status").in(statuses);
        if (categoryId != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("categoryId"), categoryId));
        }
        if (search != null) {
            spec = spec.and((root, q, cb) -> cb.like(cb.lower(root.<String>get("name")), search));
        }
        return products.findAll(spec, pageable);
    }

    /**
     * Recherche de la vitrine parmi les produits en vente. Chaque mot compte aussi comme début de mot (« rob »
     * trouve « robe ») ; sans mot exploitable, la liste habituelle.
     */
    @Transactional(readOnly = true)
    Page<Product> searchOnSale(String query, UUID categoryId, int page, int size) {
        List<String> words = query == null
                ? List.of()
                : Arrays.stream(query.split("[^\\p{L}\\p{N}]+"))
                        .filter(w -> !w.isEmpty())
                        .limit(8)
                        .toList();
        if (words.isEmpty()) {
            return search(null, ProductStatus.ACTIVE, categoryId, page, size);
        }
        String prefixes = words.stream().map(w -> w + ":*").collect(Collectors.joining(" & "));
        return products.searchOnSale(
                String.join(" ", words),
                prefixes,
                categoryId == null ? null : categoryId.toString(),
                PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE)));
    }

    /** Produits en vente dont le prix est barré, les plus récents d'abord. */
    @Transactional(readOnly = true)
    Page<Product> promotions(int page, int size) {
        Specification<Product> spec = (root, q, cb) -> cb.and(
                cb.equal(root.get("status"), ProductStatus.ACTIVE),
                cb.greaterThan(root.<Long>get("compareAtAmount"), root.<Long>get("priceAmount")));
        var sort = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        return products.findAll(spec, PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE), sort));
    }

    /** Un produit en vente, pour la vitrine. */
    @Transactional(readOnly = true)
    Product getOnSale(UUID productId) {
        Product product = find(productId);
        if (product.getStatus() != ProductStatus.ACTIVE) {
            throw new CatalogRejectedException(Reason.NOT_FOUND);
        }
        return product;
    }

    @Transactional(readOnly = true)
    Product get(UUID productId) {
        return find(productId);
    }

    /** Plafond de l'offre payée ; pendant l'essai, {@code butiki.catalog.max-products}. */
    private int maxProducts(UUID shopId) {
        return limits.forShop(shopId).map(PlanLimits.Limits::maxProducts).orElse(properties.maxProducts());
    }

    @Override
    @Transactional(readOnly = true)
    public ProductUsage products(UUID shopId) {
        return new ProductUsage(products.countByStatusIn(COUNTED), maxProducts(shopId));
    }

    /** Nombre de produits que la boutique peut encore créer avant le plafond de son offre. */
    @Transactional(readOnly = true)
    int remainingProducts() {
        return Math.max(0, maxProducts(ShopContext.require()) - (int) products.countByStatusIn(COUNTED));
    }

    /** Refusé au-delà du plafond de l'offre ; les produits archivés ne comptent pas. */
    @Transactional
    Product create(ProductRequest content, Currency currency) {
        return create(null, content, currency);
    }

    /** Comme {@link #create(ProductRequest, Currency)}, avec la référence (SKU) que l'import CSV a utilisée. */
    @Transactional
    Product create(String sku, ProductRequest content, Currency currency) {
        List<String> invalid = content.invalidFields();
        if (!invalid.isEmpty()) {
            throw new CatalogRejectedException(Reason.INVALID_PRODUCT, invalid);
        }
        if (content.status() != ProductStatus.ARCHIVED
                && products.countByStatusIn(COUNTED) >= maxProducts(ShopContext.require())) {
            throw new CatalogRejectedException(Reason.QUOTA_REACHED);
        }
        requireOwnImages(content, List.of());
        requireCategory(content.categoryId());
        Product product = products.saveAndFlush(Product.create(ShopContext.require(), content, currency, sku));
        publish(product, "CREATED");
        return product;
    }

    @Transactional
    Product update(UUID productId, ProductRequest content, Currency currency) {
        Product product = find(productId);
        if (content.version() != null && !content.version().equals(product.getVersion())) {
            throw new CatalogRejectedException(Reason.CONFLICT);
        }
        boolean wasArchived = product.getStatus() == ProductStatus.ARCHIVED;
        if (wasArchived
                && content.status() != null
                && content.status() != ProductStatus.ARCHIVED
                && products.countByStatusIn(COUNTED) >= maxProducts(ShopContext.require())) {
            throw new CatalogRejectedException(Reason.QUOTA_REACHED);
        }
        requireOwnImages(content, product.getImages());
        requireCategory(content.categoryId());
        product.apply(content, currency);
        product = products.saveAndFlush(product);
        publish(product, "UPDATED");
        return product;
    }

    /**
     * Les photos viennent des médias de la boutique. Celles déjà enregistrées sur le produit restent acceptées : une
     * ancienne adresse ne doit pas empêcher de le modifier.
     */
    private void requireOwnImages(ProductRequest content, List<ProductImage> current) {
        if (content.images() == null) {
            return;
        }
        UUID shopId = ShopContext.require();
        boolean foreign =
                content.images().stream().anyMatch(image -> !current.contains(image) && !isShopImage(image, shopId));
        if (foreign) {
            throw new CatalogRejectedException(Reason.INVALID_PRODUCT, List.of("images"));
        }
    }

    private boolean isShopImage(ProductImage image, UUID shopId) {
        return media.isShopMedia(image.url(), shopId, image.mediaId())
                && (image.srcset() == null
                        || Arrays.stream(image.srcset().split(","))
                                .map(candidate -> candidate.strip().split("\\s+")[0])
                                .allMatch(url -> media.isShopMedia(url, shopId, image.mediaId())));
    }

    /** Retrait par l'équipe ; sans effet si le produit est déjà retiré. */
    @Transactional
    void remove(UUID productId, String reason) {
        Product product = find(productId);
        if (product.getModerationStatus() != ProductModerationStatus.REMOVED) {
            product.remove(reason, clock.instant());
            publish(products.saveAndFlush(product), "UPDATED");
        }
    }

    /** Lève le retrait ; faux si le produit n'était pas retiré. */
    @Transactional
    boolean restore(UUID productId) {
        Product product = find(productId);
        if (product.getModerationStatus() != ProductModerationStatus.REMOVED) {
            return false;
        }
        product.restore(clock.instant());
        publish(products.saveAndFlush(product), "UPDATED");
        return true;
    }

    /** Retire le produit de la vente ; il reste lisible pour les commandes passées. */
    @Transactional
    void archive(UUID productId) {
        Product product = find(productId);
        if (product.getStatus() != ProductStatus.ARCHIVED) {
            product.archive();
            publish(products.saveAndFlush(product), "ARCHIVED");
        }
    }

    @Transactional(readOnly = true)
    List<Category> categories() {
        return categories.findAllByOrderByPositionAscNameAsc();
    }

    @Transactional
    Category createCategory(String rawName) {
        String name = rawName == null ? "" : rawName.strip();
        if (name.isEmpty() || name.length() > 60) {
            throw new CatalogRejectedException(Reason.INVALID_CATEGORY, List.of("name"));
        }
        if (categories.existsByNameIgnoreCase(name)) {
            throw new CatalogRejectedException(Reason.CATEGORY_EXISTS);
        }
        return categories.saveAndFlush(new Category(ShopContext.require(), name, (int) categories.count()));
    }

    /** Les produits de la catégorie restent, sans catégorie (la base remet category_id à NULL). */
    @Transactional
    void deleteCategory(UUID categoryId) {
        var id = new ShopScopedId(ShopContext.require(), categoryId);
        if (!categories.existsById(id)) {
            throw new CatalogRejectedException(Reason.NOT_FOUND);
        }
        categories.deleteById(id);
    }

    private Product find(UUID productId) {
        return products.findById(new ShopScopedId(ShopContext.require(), productId))
                .orElseThrow(() -> new CatalogRejectedException(Reason.NOT_FOUND));
    }

    private void requireCategory(UUID categoryId) {
        if (categoryId != null && !categories.existsById(new ShopScopedId(ShopContext.require(), categoryId))) {
            throw new CatalogRejectedException(Reason.UNKNOWN_CATEGORY, List.of("categoryId"));
        }
    }

    private void publish(Product product, String change) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("productId", product.getId().toString());
        data.put("change", change);
        data.put("status", product.getStatus().name());
        data.put("version", product.getVersion());
        outbox.save(new OutboxEvent(product.getShopId(), PRODUCT_CHANGED, 1, data, clock.instant()));
        events.publishEvent(new ProductChanged(product.getShopId(), product.getId()));
    }
}
