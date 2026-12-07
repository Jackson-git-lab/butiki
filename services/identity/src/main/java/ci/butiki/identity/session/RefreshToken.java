package ci.butiki.identity.session;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * Empreinte d'un jeton de rafraîchissement ; le jeton lui-même n'existe que dans le cookie du navigateur.
 *
 * <p>La clé (l'empreinte) est connue avant l'insertion : {@link Persistable} évite une lecture inutile.
 */
@Entity
@Table(name = "refresh_tokens", schema = "identity")
class RefreshToken implements Persistable<byte[]> {

    @Id
    private byte[] tokenHash;

    private UUID sessionId;
    private Instant expiresAt;
    private Instant usedAt;

    @Transient
    private boolean persisted;

    protected RefreshToken() {}

    RefreshToken(byte[] tokenHash, UUID sessionId, Instant expiresAt) {
        this.tokenHash = tokenHash;
        this.sessionId = sessionId;
        this.expiresAt = expiresAt;
    }

    UUID sessionId() {
        return sessionId;
    }

    Instant expiresAt() {
        return expiresAt;
    }

    /** {@code null} tant que le jeton n'a pas été échangé. */
    Instant usedAt() {
        return usedAt;
    }

    @PostLoad
    @PostPersist
    void markPersisted() {
        persisted = true;
    }

    @Override
    public byte[] getId() {
        return tokenHash;
    }

    @Override
    public boolean isNew() {
        return !persisted;
    }
}
