package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.ShopFilter;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

/**
 * Client d'une boutique : créé à sa première commande, retrouvé ensuite par son téléphone ou son e-mail. Les
 * compteurs de commandes ne sont jamais écrits par l'entité : ils se recalculent par {@link ShopCustomerRepository},
 * pour qu'une modification de la fiche n'écrase pas une commande qui vient d'arriver.
 *
 * <p>Effacé à la demande, il perd son identité et ses consentements ; la ligne reste, avec ses compteurs, pour que
 * les commandes comptables gardent leur rattachement.
 */
@Entity
@Table(name = "shop_customers", schema = "orders")
@IdClass(ShopCustomerKey.class)
@Filter(name = ShopFilter.NAME)
public class ShopCustomer {

    @Id
    @Column(name = "shop_id")
    private UUID shopId;

    @Id
    @Column(name = "id")
    private UUID id;

    private String name;
    private String phone;
    private String email;
    private boolean smsMarketingConsent;
    private Instant smsConsentChangedAt;
    private String smsConsentVersion;
    private boolean emailMarketingConsent;
    private Instant emailConsentChangedAt;

    @Column(updatable = false)
    private int ordersCount;

    @Column(updatable = false)
    private long totalSpentAmount;

    @Column(updatable = false)
    private String currency;

    @Column(updatable = false)
    private Instant lastOrderAt;

    private Instant erasedAt;

    @Version
    private Long version;

    @Generated(event = EventType.INSERT)
    @Column(insertable = false, updatable = false)
    private Instant createdAt;

    protected ShopCustomer() {}

    /** Change ce que le commerçant peut corriger ; sans effet sur un client effacé (refusé avant). */
    void rename(String name, String email) {
        this.name = name;
        this.email = email;
    }

    /** Retire les consentements demandés ; la date ne bouge que si le consentement était donné. */
    void revokeConsents(boolean sms, boolean emailChannel, Instant now) {
        if (sms && smsMarketingConsent) {
            smsMarketingConsent = false;
            smsConsentChangedAt = now;
            smsConsentVersion = null;
        }
        if (emailChannel && emailMarketingConsent) {
            emailMarketingConsent = false;
            emailConsentChangedAt = now;
        }
    }

    /** Supprime l'identité et les consentements ; les compteurs restent. */
    void erase(Instant now) {
        name = null;
        phone = null;
        email = null;
        smsMarketingConsent = false;
        smsConsentVersion = null;
        emailMarketingConsent = false;
        erasedAt = now;
    }

    public boolean isErased() {
        return erasedAt != null;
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

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public boolean isSmsMarketingConsent() {
        return smsMarketingConsent;
    }

    public Instant getSmsConsentChangedAt() {
        return smsConsentChangedAt;
    }

    public String getSmsConsentVersion() {
        return smsConsentVersion;
    }

    public boolean isEmailMarketingConsent() {
        return emailMarketingConsent;
    }

    public Instant getEmailConsentChangedAt() {
        return emailConsentChangedAt;
    }

    public int getOrdersCount() {
        return ordersCount;
    }

    public long getTotalSpentAmount() {
        return totalSpentAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public Instant getLastOrderAt() {
        return lastOrderAt;
    }

    public Instant getErasedAt() {
        return erasedAt;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
