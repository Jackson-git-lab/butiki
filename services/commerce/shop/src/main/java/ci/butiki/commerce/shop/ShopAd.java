package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.MediaImages;
import ci.butiki.commerce.tenancy.ShopFilter;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Filter;

/** Une bannière ou un emplacement de l'accueil. */
@Entity
@Table(name = "shop_ads", schema = "shop")
@IdClass(ShopAd.Key.class)
@Filter(name = ShopFilter.NAME)
class ShopAd {

    /** Clé {@code (shop_id, id)}. */
    static class Key implements Serializable {
        private UUID shopId;
        private UUID id;

        protected Key() {}

        Key(UUID shopId, UUID id) {
            this.shopId = shopId;
            this.id = id;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && Objects.equals(shopId, k.shopId) && Objects.equals(id, k.id);
        }

        @Override
        public int hashCode() {
            return Objects.hash(shopId, id);
        }
    }

    @Id
    @Column(name = "shop_id")
    private UUID shopId;

    @Id
    @Column(name = "id")
    private UUID id;

    @Enumerated(EnumType.STRING)
    private AdKind kind;

    private int position;
    private UUID mediaId;
    private String imageUrl;
    private String imageSrcset;
    private String title;
    private String body;
    private String cta;

    @Enumerated(EnumType.STRING)
    private AdTone tone;

    private String terms;

    @Enumerated(EnumType.STRING)
    private AdTargetType targetType;

    private UUID targetId;
    private boolean active;
    private LocalDate endsOn;

    /** Null tant que la publicité n'est pas enregistrée : Spring Data sait ainsi qu'elle est nouvelle. */
    @Version
    private Long version;

    protected ShopAd() {}

    ShopAd(UUID shopId, AdKind kind, int position) {
        this.shopId = Objects.requireNonNull(shopId, "shopId");
        this.id = Ids.next();
        this.kind = Objects.requireNonNull(kind, "kind");
        this.position = position;
    }

    /** Applique une demande déjà normalisée et vérifiée. */
    void change(AdRequest request, MediaImages.Image image) {
        this.mediaId = request.mediaId();
        this.imageUrl = image.url();
        this.imageSrcset = image.srcset();
        this.title = request.title();
        this.body = request.body();
        this.cta = request.cta();
        this.tone = request.tone();
        this.terms = request.terms();
        this.targetType = request.targetType();
        this.targetId = request.targetId();
        this.active = request.active();
        this.endsOn = request.endsOn();
    }

    void moveTo(int position) {
        this.position = position;
    }

    boolean isExpired(LocalDate today) {
        return endsOn != null && endsOn.isBefore(today);
    }

    UUID getId() {
        return id;
    }

    AdKind getKind() {
        return kind;
    }

    int getPosition() {
        return position;
    }

    UUID getMediaId() {
        return mediaId;
    }

    String getImageUrl() {
        return imageUrl;
    }

    String getImageSrcset() {
        return imageSrcset;
    }

    String getTitle() {
        return title;
    }

    String getBody() {
        return body;
    }

    String getCta() {
        return cta;
    }

    AdTone getTone() {
        return tone;
    }

    String getTerms() {
        return terms;
    }

    AdTargetType getTargetType() {
        return targetType;
    }

    UUID getTargetId() {
        return targetId;
    }

    boolean isActive() {
        return active;
    }

    LocalDate getEndsOn() {
        return endsOn;
    }

    long getVersion() {
        return version == null ? 0 : version;
    }
}
