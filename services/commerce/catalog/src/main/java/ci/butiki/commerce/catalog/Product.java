package ci.butiki.commerce.catalog;

import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopFilter;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.generator.EventType;
import org.hibernate.type.SqlTypes;

/** Un produit de la boutique et ses variantes. Les règles de contenu sont dans {@link ProductRequest}. */
@Entity
@Table(name = "products", schema = "catalog")
@IdClass(ShopScopedId.class)
@Filter(name = ShopFilter.NAME)
public class Product {

    @Id
    @Column(name = "shop_id")
    private UUID shopId;

    @Id
    @Column(name = "id")
    private UUID id;

    private String name;
    private String sku;
    private String description;
    private long priceAmount;
    private Long compareAtAmount;
    private String currency;

    @Enumerated(EnumType.STRING)
    private ProductStatus status;

    private UUID categoryId;

    @Enumerated(EnumType.STRING)
    private ProductModerationStatus moderationStatus = ProductModerationStatus.ACTIVE;

    private String moderationReason;
    private Instant moderatedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> attributes = new HashMap<>();

    private int stockQuantity;
    private int lowStockThreshold;

    @JdbcTypeCode(SqlTypes.JSON)
    private List<ProductImage> images = new ArrayList<>();

    // Toujours affichées avec le produit (partie de l'agrégat) : chargées avec lui, par lots pour une liste.
    @ElementCollection(fetch = FetchType.EAGER)
    @BatchSize(size = 100)
    @CollectionTable(
            name = "product_variants",
            schema = "catalog",
            joinColumns = {
                @JoinColumn(name = "shop_id", referencedColumnName = "shop_id"),
                @JoinColumn(name = "product_id", referencedColumnName = "id")
            })
    @OrderColumn(name = "position")
    private List<ProductVariant> variants = new ArrayList<>();

    /** Null tant que le produit n'est pas enregistré : Spring Data sait ainsi qu'il est nouveau. */
    @Version
    private Long version;

    @Generated(event = EventType.INSERT)
    @Column(insertable = false, updatable = false)
    private Instant createdAt;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(insertable = false, updatable = false)
    private Instant updatedAt;

    protected Product() {}

    /** Nouveau produit de la boutique, dans la devise de son pays ; refusé si le contenu est invalide. */
    static Product create(UUID shopId, ProductRequest content, Currency currency) {
        return create(shopId, content, currency, null);
    }

    /** Nouveau produit repéré par sa référence (SKU), unique dans la boutique ; {@code null} : sans référence. */
    static Product create(UUID shopId, ProductRequest content, Currency currency, String sku) {
        Product product = new Product();
        product.shopId = Objects.requireNonNull(shopId, "shopId");
        product.id = Ids.next();
        product.sku = sku;
        product.apply(content, currency);
        return product;
    }

    /** Remplace tout le contenu. Une variante qui garde son {@code id} reste la même variante. */
    void apply(ProductRequest content, Currency shopCurrency) {
        List<String> invalid = content.invalidFields();
        if (!invalid.isEmpty()) {
            throw new CatalogRejectedException(CatalogRejectedException.Reason.INVALID_PRODUCT, invalid);
        }
        if (moderationStatus == ProductModerationStatus.REMOVED && content.status() == ProductStatus.ACTIVE) {
            throw new CatalogRejectedException(CatalogRejectedException.Reason.PRODUCT_REMOVED);
        }
        name = content.trimmedName();
        description = content.description() == null || content.description().isBlank()
                ? null
                : content.description().strip();
        priceAmount = content.priceAmount();
        compareAtAmount = content.compareAtAmount();
        currency = shopCurrency.getCurrencyCode();
        status = content.status() == null ? ProductStatus.DRAFT : content.status();
        categoryId = content.categoryId();
        attributes = content.attributes() == null ? new HashMap<>() : new HashMap<>(content.attributes());
        lowStockThreshold = content.lowStockThreshold() == null ? 0 : content.lowStockThreshold();
        images = content.images() == null ? new ArrayList<>() : new ArrayList<>(content.images());

        variants.clear();
        if (content.variants() != null) {
            for (var v : content.variants()) {
                variants.add(new ProductVariant(
                        v.id() == null ? Ids.next() : v.id(),
                        v.options(),
                        v.sku() == null || v.sku().isBlank() ? null : v.sku().strip(),
                        v.priceAmount(),
                        v.stockQuantity() == null ? 0 : v.stockQuantity()));
            }
        }
        stockQuantity = variants.isEmpty()
                ? (content.stockQuantity() == null ? 0 : content.stockQuantity())
                : variants.stream().mapToInt(ProductVariant::getStockQuantity).sum();
    }

    public List<ProductImage> getImages() {
        return images == null ? List.of() : List.copyOf(images);
    }

    void archive() {
        status = ProductStatus.ARCHIVED;
    }

    /** Retrait par l'équipe : hors vente (un produit archivé le reste). */
    void remove(String reason, Instant at) {
        moderationStatus = ProductModerationStatus.REMOVED;
        moderationReason = reason;
        moderatedAt = at;
        if (status == ProductStatus.ACTIVE) {
            status = ProductStatus.DRAFT;
        }
    }

    /** Le produit reste en brouillon : au commerçant de le remettre en vente. */
    void restore(Instant at) {
        moderationStatus = ProductModerationStatus.ACTIVE;
        moderationReason = null;
        moderatedAt = at;
    }

    /** Stock au niveau d'alerte ou en dessous (seuil 0 : pas d'alerte). */
    public boolean isLowStock() {
        return lowStockThreshold > 0 && stockQuantity <= lowStockThreshold;
    }

    public UUID getShopId() {
        return shopId;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getSku() {
        return sku;
    }

    public String getDescription() {
        return description;
    }

    public long getPriceAmount() {
        return priceAmount;
    }

    public Long getCompareAtAmount() {
        return compareAtAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public ProductStatus getStatus() {
        return status;
    }

    public ProductModerationStatus getModerationStatus() {
        return moderationStatus;
    }

    public String getModerationReason() {
        return moderationReason;
    }

    public Instant getModeratedAt() {
        return moderatedAt;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public Map<String, String> getAttributes() {
        return attributes;
    }

    public int getStockQuantity() {
        return stockQuantity;
    }

    public int getLowStockThreshold() {
        return lowStockThreshold;
    }

    public List<ProductVariant> getVariants() {
        return variants;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
