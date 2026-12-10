package ci.butiki.commerce.catalog;

import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopFilter;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.Filter;

/** Catégorie (collection) de produits. */
@Entity
@Table(name = "categories", schema = "catalog")
@IdClass(ShopScopedId.class)
@Filter(name = ShopFilter.NAME)
public class Category {

    @Id
    @Column(name = "shop_id")
    private UUID shopId;

    @Id
    @Column(name = "id")
    private UUID id;

    private String name;
    private int position;

    protected Category() {}

    Category(UUID shopId, String name, int position) {
        this.shopId = shopId;
        this.id = Ids.next();
        this.name = name;
        this.position = position;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public int getPosition() {
        return position;
    }
}
