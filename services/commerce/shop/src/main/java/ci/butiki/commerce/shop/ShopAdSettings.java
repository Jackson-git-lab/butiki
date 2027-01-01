package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.ShopFilter;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Messages du bandeau et fin de la vente flash d'une boutique. */
@Entity
@Table(name = "shop_ad_settings", schema = "shop")
@Filter(name = ShopFilter.NAME)
class ShopAdSettings {

    @Id
    @Column(name = "shop_id")
    private UUID shopId;

    @JdbcTypeCode(SqlTypes.ARRAY)
    private String[] ticker = new String[0];

    private Instant flashSaleEndsAt;

    protected ShopAdSettings() {}

    ShopAdSettings(UUID shopId) {
        this.shopId = shopId;
    }

    void change(List<String> ticker, Instant flashSaleEndsAt) {
        this.ticker = ticker.toArray(String[]::new);
        this.flashSaleEndsAt = flashSaleEndsAt;
    }

    List<String> getTicker() {
        return List.of(ticker);
    }

    Instant getFlashSaleEndsAt() {
        return flashSaleEndsAt;
    }
}
