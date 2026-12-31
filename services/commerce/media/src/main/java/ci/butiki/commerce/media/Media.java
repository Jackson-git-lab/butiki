package ci.butiki.commerce.media;

import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopFilter;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.IntStream;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Une image de la boutique : où en est son traitement, et les largeurs disponibles. */
@Entity
@Table(name = "media", schema = "media")
@IdClass(Media.Key.class)
@Filter(name = ShopFilter.NAME)
public class Media {

    /** Clé {@code (shop_id, id)}. */
    public static class Key implements Serializable {
        private UUID shopId;
        private UUID id;

        protected Key() {}

        public Key(UUID shopId, UUID id) {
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
    private MediaStatus status;

    private String contentType;
    private long sizeBytes;
    private Integer width;
    private Integer height;

    @JdbcTypeCode(SqlTypes.ARRAY)
    private Integer[] widths = new Integer[0];

    private int version = 1;
    private String failureReason;

    protected Media() {}

    Media(UUID shopId, String contentType, long sizeBytes) {
        this.shopId = Objects.requireNonNull(shopId, "shopId");
        this.id = Ids.next();
        this.status = MediaStatus.PENDING_UPLOAD;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
    }

    /** Clé de l'original dans le stockage. */
    String originalKey() {
        return "shops/" + shopId + "/media/" + id + "/original";
    }

    /** Clé d'une largeur : la version en fait partie, l'URL peut donc être mise en cache pour toujours. */
    String sizeKey(int width) {
        return "shops/" + shopId + "/media/" + id + "/v" + version + "/" + width + ".webp";
    }

    /** Les clés de toutes les largeurs, versions précédentes comprises. */
    List<String> allSizeKeys() {
        return IntStream.rangeClosed(1, version)
                .boxed()
                .flatMap(v -> getWidths().stream()
                        .map(width -> "shops/" + shopId + "/media/" + id + "/v" + v + "/" + width + ".webp"))
                .toList();
    }

    void processing() {
        status = MediaStatus.PROCESSING;
    }

    void ready(int width, int height, List<Integer> widths) {
        this.status = MediaStatus.READY;
        this.width = width;
        this.height = height;
        this.widths = widths.toArray(Integer[]::new);
        this.failureReason = null;
    }

    void failed(String reason) {
        status = MediaStatus.FAILED;
        failureReason = reason;
    }

    public UUID getShopId() {
        return shopId;
    }

    public UUID getId() {
        return id;
    }

    public MediaStatus getStatus() {
        return status;
    }

    public String getContentType() {
        return contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public Integer getWidth() {
        return width;
    }

    public Integer getHeight() {
        return height;
    }

    public List<Integer> getWidths() {
        return List.of(widths);
    }

    public String getFailureReason() {
        return failureReason;
    }
}
