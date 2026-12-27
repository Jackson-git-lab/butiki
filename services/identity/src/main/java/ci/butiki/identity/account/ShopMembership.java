package ci.butiki.identity.account;

import ci.butiki.security.StaffPermission;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;
import org.springframework.data.domain.Persistable;

/**
 * Rôle d'un compte dans une boutique : {@code SHOP_OWNER} (un seul par boutique) ou {@code SHOP_STAFF}.
 *
 * <p>La clé est connue avant l'insertion : {@link Persistable} évite à Spring Data une lecture inutile pour savoir
 * s'il doit insérer ou mettre à jour.
 */
@Entity
@Table(name = "shop_memberships", schema = "identity")
public class ShopMembership implements Persistable<ShopMembershipId> {

    @EmbeddedId
    private ShopMembershipId id;

    @Enumerated(EnumType.STRING)
    private Role role;

    /** Vide pour le propriétaire. */
    @Enumerated(EnumType.STRING)
    private StaffProfile staffProfile;

    /** Copie du nom de la boutique ; vide pour les appartenances qui ne l'ont pas reçu. */
    private String shopName;

    @Generated(event = EventType.INSERT)
    @Column(insertable = false, updatable = false)
    private Instant createdAt;

    @Transient
    private boolean persisted;

    protected ShopMembership() {}

    private ShopMembership(UUID shopId, UUID accountId, Role role) {
        this.id = new ShopMembershipId(shopId, accountId);
        this.role = requireShopRole(role);
    }

    public static ShopMembership owner(UUID shopId, UUID accountId) {
        return new ShopMembership(shopId, accountId, Role.SHOP_OWNER);
    }

    public static ShopMembership staff(UUID shopId, UUID accountId) {
        return new ShopMembership(shopId, accountId, Role.SHOP_STAFF);
    }

    public static ShopMembership staff(UUID shopId, UUID accountId, StaffProfile profile, String shopName) {
        ShopMembership membership = staff(shopId, accountId);
        membership.staffProfile = profile;
        membership.shopName = shopName;
        return membership;
    }

    public void changeRole(Role newRole) {
        role = requireShopRole(newRole);
        if (role == Role.SHOP_OWNER) {
            staffProfile = null;
        }
    }

    private static Role requireShopRole(Role role) {
        if (role == null || !role.isShopRole()) {
            throw new IllegalArgumentException(role + " n'est pas un rôle de boutique");
        }
        return role;
    }

    @PostLoad
    @PostPersist
    void markPersisted() {
        persisted = true;
    }

    @Override
    public ShopMembershipId getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return !persisted;
    }

    public UUID shopId() {
        return id.shopId();
    }

    public UUID accountId() {
        return id.accountId();
    }

    public Role role() {
        return role;
    }

    /** Vide pour le propriétaire, et pour un employé sans profil (aucune permission). */
    public Optional<StaffProfile> staffProfile() {
        return Optional.ofNullable(staffProfile);
    }

    public Optional<String> shopName() {
        return Optional.ofNullable(shopName);
    }

    /** Permissions portées par le jeton d'un employé. */
    public List<StaffPermission> staffPermissions() {
        return role == Role.SHOP_STAFF && staffProfile != null ? staffProfile.permissions() : List.of();
    }

    public Instant createdAt() {
        return createdAt;
    }
}
