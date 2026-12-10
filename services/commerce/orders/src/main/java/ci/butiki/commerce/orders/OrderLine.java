package ci.butiki.commerce.orders;

import jakarta.persistence.Embeddable;
import java.util.UUID;

/**
 * Ligne de commande. Nom et prix sont copiés au moment de l'achat : modifier le produit ensuite ne change pas
 * une commande déjà passée.
 */
@Embeddable
public class OrderLine {

    private UUID productId;
    private UUID variantId;
    private String productName;
    private String variantLabel;
    private int quantity;
    private long unitPriceAmount;

    protected OrderLine() {}

    public OrderLine(
            UUID productId,
            UUID variantId,
            String productName,
            String variantLabel,
            int quantity,
            long unitPriceAmount) {
        if (quantity < 1 || unitPriceAmount < 0) {
            throw new IllegalArgumentException("Quantité ou prix invalide");
        }
        this.productId = productId;
        this.variantId = variantId;
        this.productName = productName;
        this.variantLabel = variantLabel;
        this.quantity = quantity;
        this.unitPriceAmount = unitPriceAmount;
    }

    public long amount() {
        return unitPriceAmount * quantity;
    }

    public UUID getProductId() {
        return productId;
    }

    public UUID getVariantId() {
        return variantId;
    }

    public String getProductName() {
        return productName;
    }

    public String getVariantLabel() {
        return variantLabel;
    }

    public int getQuantity() {
        return quantity;
    }

    public long getUnitPriceAmount() {
        return unitPriceAmount;
    }
}
