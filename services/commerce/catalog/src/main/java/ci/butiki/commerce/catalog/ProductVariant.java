package ci.butiki.commerce.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Déclinaison d'un produit : ses options (« taille » : « M », « couleur » : « rouge »), son stock et, si besoin,
 * son propre prix. Fait partie du produit : elle n'existe et ne change qu'avec lui.
 */
@Embeddable
public class ProductVariant {

    @Column(name = "id")
    private UUID id;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> options;

    private String sku;

    private Long priceAmount;

    private int stockQuantity;

    protected ProductVariant() {}

    ProductVariant(UUID id, Map<String, String> options, String sku, Long priceAmount, int stockQuantity) {
        this.id = id;
        this.options = Map.copyOf(options);
        this.sku = sku;
        this.priceAmount = priceAmount;
        this.stockQuantity = stockQuantity;
    }

    public UUID getId() {
        return id;
    }

    public Map<String, String> getOptions() {
        return options;
    }

    public String getSku() {
        return sku;
    }

    public Long getPriceAmount() {
        return priceAmount;
    }

    public int getStockQuantity() {
        return stockQuantity;
    }
}
