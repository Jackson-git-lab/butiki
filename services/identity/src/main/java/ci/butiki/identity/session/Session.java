package ci.butiki.identity.session;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

/**
 * Une connexion sur un appareil. Ses jetons de rafraîchissement successifs forment une même famille.
 *
 * <p>Seules les colonnes modifiées sont écrites : un renouvellement en cours n'efface pas une fermeture décidée
 * pendant ce temps par une autre requête.
 */
@Entity
@DynamicUpdate
@Table(name = "sessions", schema = "identity")
public class Session {

    /** Pourquoi une session a été fermée avant son expiration. */
    public enum RevokedReason {
        LOGOUT,
        /** Un jeton déjà échangé est revenu : il a été copié. */
        REUSE_DETECTED,
        ACCOUNT_SUSPENDED,
        PHONE_CHANGED,
        ACCOUNT_ERASED,
        /** Fermée depuis la liste des appareils connectés. */
        REVOKED_BY_USER
    }

    /** Valeur d'{@code amr} qui dit qu'un second facteur a été saisi. */
    public static final String MFA = "mfa";

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    private UUID accountId;
    private UUID shopId;
    private String userAgent;
    private Instant lastUsedAt;
    private Instant expiresAt;
    private Instant revokedAt;

    /** Méthodes d'authentification de la session : {@code sms}, {@code email} ou {@code google}, puis {@code otp}/{@code recovery} et {@code mfa}. */
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]")
    private String[] amr = new String[0];

    /** Dernière authentification forte (connexion ou élévation par TOTP) ; vide : l'heure de la connexion. */
    private Instant authenticatedAt;

    /** Posée par la base : l'heure de la connexion. */
    @Column(insertable = false, updatable = false)
    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    private RevokedReason revokedReason;

    protected Session() {}

    static Session open(UUID accountId, UUID shopId, String userAgent, String amr, Instant now, Instant expiresAt) {
        Session session = new Session();
        session.accountId = accountId;
        session.shopId = shopId;
        session.userAgent = userAgent;
        session.amr = new String[] {amr};
        session.lastUsedAt = now;
        session.expiresAt = expiresAt;
        return session;
    }

    /** La session vit 30 jours après son dernier usage, comme son jeton courant. */
    void touch(Instant now, Instant newExpiresAt) {
        lastUsedAt = now;
        expiresAt = newExpiresAt;
    }

    /** Second facteur saisi : la session devient complète et la dernière authentification est maintenant. */
    void elevate(String factor, Instant now) {
        var merged = new LinkedHashSet<>(amr());
        merged.add(factor);
        merged.add(MFA);
        amr = merged.toArray(String[]::new);
        authenticatedAt = now;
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

    public List<String> amr() {
        return amr == null ? new ArrayList<>() : new ArrayList<>(List.of(amr));
    }

    public boolean hasMfa() {
        return amr().contains(MFA);
    }

    /** Dernière authentification forte ; {@code createdAt} tant qu'aucune élévation n'a eu lieu. */
    public Instant authTime() {
        return authenticatedAt != null ? authenticatedAt : createdAt;
    }

    public UUID id() {
        return id;
    }

    public String userAgent() {
        return userAgent;
    }

    public Instant lastUsedAt() {
        return lastUsedAt;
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
