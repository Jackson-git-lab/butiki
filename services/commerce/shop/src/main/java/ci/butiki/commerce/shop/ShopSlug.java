package ci.butiki.commerce.shop;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/** Une entrée de l'annuaire public adresse → boutique. Pas de filtre : il sert avant de connaître la boutique. */
@Entity
@Table(name = "shop_slugs", schema = "shop")
public class ShopSlug {

    @Id
    private String slug;

    private UUID shopId;

    protected ShopSlug() {}

    public ShopSlug(String slug, UUID shopId) {
        this.slug = slug;
        this.shopId = shopId;
    }

    public String getSlug() {
        return slug;
    }

    public UUID getShopId() {
        return shopId;
    }
}
