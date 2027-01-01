package ci.butiki.identity.admin;

import ci.butiki.identity.account.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.generator.EventType;

/**
 * Une ligne du journal des changements de rôle de plateforme. Le journal est en ajout seul : l'entité n'a aucun
 * modificateur et la base refuse toute modification ou suppression (déclencheur).
 */
@Entity
@Table(name = "platform_role_changes", schema = "identity")
public class PlatformRoleChange {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    private UUID actorId;
    private UUID accountId;

    @Enumerated(EnumType.STRING)
    private Role oldRole;

    @Enumerated(EnumType.STRING)
    private Role newRole;

    private byte[] ipHash;
    private String reason;

    @Generated(event = EventType.INSERT)
    @Column(insertable = false, updatable = false)
    private Instant createdAt;

    protected PlatformRoleChange() {}

    PlatformRoleChange(UUID actorId, UUID accountId, Role oldRole, Role newRole, String reason, byte[] ipHash) {
        this.reason = reason;
        this.actorId = actorId;
        this.accountId = accountId;
        this.oldRole = oldRole;
        this.newRole = newRole;
        this.ipHash = ipHash;
    }

    public UUID id() {
        return id;
    }

    public UUID actorId() {
        return actorId;
    }

    public UUID accountId() {
        return accountId;
    }

    public Role oldRole() {
        return oldRole;
    }

    public Role newRole() {
        return newRole;
    }

    public String reason() {
        return reason;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
