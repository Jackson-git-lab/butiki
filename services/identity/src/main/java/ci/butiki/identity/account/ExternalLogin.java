package ci.butiki.identity.account;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

/** Un compte chez un fournisseur d'identité (Google), rattaché à un compte Butiki. */
@Entity
@Table(name = "external_logins", schema = "identity")
public class ExternalLogin {

    public enum Provider {
        GOOGLE
    }

    /** Identifiant chez le fournisseur : le couple (fournisseur, sub) ne change jamais. */
    @Embeddable
    public record Id(@Enumerated(EnumType.STRING) Provider provider, String subject) {}

    @EmbeddedId
    private Id id;

    private UUID accountId;

    @Generated(event = EventType.INSERT)
    @Column(insertable = false, updatable = false)
    private Instant createdAt;

    protected ExternalLogin() {}

    public ExternalLogin(Provider provider, String subject, UUID accountId) {
        this.id = new Id(provider, subject);
        this.accountId = accountId;
    }

    public UUID accountId() {
        return accountId;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
