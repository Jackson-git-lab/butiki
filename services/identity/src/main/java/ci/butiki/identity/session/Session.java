package ci.butiki.identity.session;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/** Une connexion sur un appareil. Ses jetons de rafraîchissement successifs forment une même famille. */
@Entity
@Table(name = "sessions", schema = "identity")
public class Session {

    /** Pourquoi une session a été fermée avant son expiration. */
    public enum RevokedReason {
        LOGOUT,
        /** Un jeton déjà échangé est revenu : il a été copié. */
        REUSE_DETECTED,
        ACCOUNT_SUSPENDED
    }

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    private UUID accountId;
    private UUID shopId;
    private String userAgent;
    private Instant lastUsedAt;
    private Instant expiresAt;
    private Instant revokedAt;

    /** Posée par la base : l'heure de la connexion. */
    @Column(insertable = false, updatable = false)
    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    private RevokedReason revokedReason;

    protected Session() {}

    static Session open(UUID accountId, UUID shopId, String userAgent, Instant now, Instant expiresAt) {
        Session session = new Session();
        session.accountId = accountId;
        session.shopId = shopId;
        session.userAgent = userAgent;
        session.lastUsedAt = now;
        session.expiresAt = expiresAt;
        return session;
    }

    /** La session vit 30 jours après son dernier usage, comme son jeton courant. */
    void touch(Instant now, Instant newExpiresAt) {
        lastUsedAt = now;
        expiresAt = newExpiresAt;
    }

    void changeShop(UUID newShopId) {
        shopId = newShopId;
    }

    /** Ne remplace pas une première révocation : sa raison est celle qui compte. */
    void revoke(RevokedReason reason, Instant at) {
        if (revokedAt == null) {
            revokedAt = at;
            revokedReason = reason;
        }
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public UUID id() {
        return id;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public UUID accountId() {
        return accountId;
    }

    public Optional<UUID> shopId() {
        return Optional.ofNullable(shopId);
    }

    public Instant expiresAt() {
        return expiresAt;
    }

    public Optional<RevokedReason> revokedReason() {
        return Optional.ofNullable(revokedReason);
    }
}
