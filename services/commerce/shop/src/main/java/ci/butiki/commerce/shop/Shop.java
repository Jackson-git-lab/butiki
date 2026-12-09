package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.ShopFilter;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.generator.EventType;
import org.hibernate.type.SqlTypes;

/**
 * Une boutique. Son {@code id} est le {@code shop_id} de toutes ses données : le filtre « boutique courante »
 * porte donc ici sur {@code id}.
 *
 * <p>L'identifiant est choisi avant l'écriture ({@code Ids.next()}) : la Row-Level Security n'accepte la ligne
 * que pour la boutique courante.
 */
@Entity
@Table(name = "shops", schema = "shop")
@Filter(name = ShopFilter.NAME, condition = "id = :" + ShopFilter.PARAMETER)
public class Shop {

    @Id
    private UUID id;

    private String slug;
    private String name;

    @Enumerated(EnumType.STRING)
    private ShopCategory category;

    @Enumerated(EnumType.STRING)
    private ShopTemplate template;

    @JdbcTypeCode(SqlTypes.JSON)
    private ShopTheme theme = ShopTheme.DEFAULT;

    @Enumerated(EnumType.STRING)
    private ShopStatus status = ShopStatus.DRAFT;

    private UUID ownerAccountId;

    /** Null tant que la boutique n'est pas enregistrée : Spring Data sait ainsi qu'elle est nouvelle. */
    @Version
    private Long version;

    @Generated(event = EventType.INSERT)
    @Column(insertable = false, updatable = false)
    private Instant createdAt;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(insertable = false, updatable = false)
    private Instant updatedAt;

    protected Shop() {}

    public Shop(UUID id, String slug, String name, ShopCategory category, ShopTemplate template, UUID ownerAccountId) {
        this.id = Objects.requireNonNull(id, "id");
        this.slug = Objects.requireNonNull(slug, "slug");
        this.name = Objects.requireNonNull(name, "name").strip();
        this.category = Objects.requireNonNull(category, "category");
        this.template = Objects.requireNonNull(template, "template");
        this.ownerAccountId = Objects.requireNonNull(ownerAccountId, "ownerAccountId");
    }

    public void changeTheme(ShopTheme theme) {
        this.theme = Objects.requireNonNull(theme, "theme");
    }

    public UUID getId() {
        return id;
    }

    public String getSlug() {
        return slug;
    }

    public String getName() {
        return name;
    }

    public ShopCategory getCategory() {
        return category;
    }

    public ShopTemplate getTemplate() {
        return template;
    }

    public ShopTheme getTheme() {
        return theme;
    }

    public ShopStatus getStatus() {
        return status;
    }

    public UUID getOwnerAccountId() {
        return ownerAccountId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
