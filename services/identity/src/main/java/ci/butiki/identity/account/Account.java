package ci.butiki.identity.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.generator.EventType;

/**
 * Un compte : une personne qui se connecte par téléphone ou par e-mail.
 *
 * <p>Le téléphone et l'e-mail sont toujours normalisés avant d'être enregistrés ({@link PhoneNumbers},
 * {@link Emails}) ; la base refuse un compte sans l'un ni l'autre.
 */
@Entity
@Table(name = "accounts", schema = "identity")
public class Account {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    private String phone;
    private Instant phoneVerifiedAt;
    private String email;
    private Instant emailVerifiedAt;
    private String displayName;
    private String locale = "fr";

    @Enumerated(EnumType.STRING)
    private AccountStatus status = AccountStatus.ACTIVE;

    @Enumerated(EnumType.STRING)
    private Role platformRole;

    @Version
    private long version;

    @Generated(event = EventType.INSERT)
    @Column(insertable = false, updatable = false)
    private Instant createdAt;

    /** Mise à jour par le déclencheur set_updated_at, relue après chaque écriture. */
    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(insertable = false, updatable = false)
    private Instant updatedAt;

    protected Account() {}

    public static Account withPhone(String phone) {
        Account account = new Account();
        account.phone = PhoneNumbers.normalize(phone);
        return account;
    }

    public static Account withEmail(String email) {
        Account account = new Account();
        account.email = Emails.normalize(email);
        return account;
    }

    /** Le numéro a été prouvé par un code OTP. */
    public void markPhoneVerified(Instant at) {
        phoneVerifiedAt = at;
    }

    public void markEmailVerified(Instant at) {
        emailVerifiedAt = at;
    }

    /** Un nouveau numéro doit être vérifié de nouveau. */
    public void changePhone(String newPhone) {
        String normalized = PhoneNumbers.normalize(newPhone);
        if (!normalized.equals(phone)) {
            phone = normalized;
            phoneVerifiedAt = null;
        }
    }

    public void changeEmail(String newEmail) {
        String normalized = Emails.normalize(newEmail);
        if (!normalized.equals(email)) {
            email = normalized;
            emailVerifiedAt = null;
        }
    }

    public void rename(String newDisplayName) {
        displayName = newDisplayName == null || newDisplayName.isBlank() ? null : newDisplayName.strip();
    }

    public void changeLocale(String newLocale) {
        if (!"fr".equals(newLocale) && !"en".equals(newLocale)) {
            throw new IllegalArgumentException("Langue non prise en charge : " + newLocale);
        }
        locale = newLocale;
    }

    public void suspend() {
        status = AccountStatus.SUSPENDED;
    }

    public void reactivate() {
        status = AccountStatus.ACTIVE;
    }

    public void startErasure() {
        status = AccountStatus.ERASING;
    }

    /** La suppression est refusée : le compte redevient utilisable. */
    public void abandonErasure() {
        if (status == AccountStatus.ERASING) {
            status = AccountStatus.ACTIVE;
        }
    }

    public boolean isBeingErased() {
        return status == AccountStatus.ERASING;
    }

    /** Donne un rôle de l'équipe Butiki ({@code SUPPORT} ou {@code ADMIN}) ; {@code null} le retire. */
    public void assignPlatformRole(Role role) {
        if (role != null && !role.isPlatformRole()) {
            throw new IllegalArgumentException(role + " n'est pas un rôle de la plateforme");
        }
        platformRole = role;
    }

    /** Rôles valables hors de toute boutique : toujours CUSTOMER, plus le rôle de la plateforme s'il existe. */
    public Set<Role> globalRoles() {
        return platformRole == null ? EnumSet.of(Role.CUSTOMER) : EnumSet.of(Role.CUSTOMER, platformRole);
    }

    public boolean isActive() {
        return status == AccountStatus.ACTIVE;
    }

    public UUID id() {
        return id;
    }

    public Optional<String> phone() {
        return Optional.ofNullable(phone);
    }

    public boolean isPhoneVerified() {
        return phoneVerifiedAt != null;
    }

    public Optional<String> email() {
        return Optional.ofNullable(email);
    }

    public boolean isEmailVerified() {
        return emailVerifiedAt != null;
    }

    public Optional<String> displayName() {
        return Optional.ofNullable(displayName);
    }

    public String locale() {
        return locale;
    }

    public AccountStatus status() {
        return status;
    }

    public Optional<Role> platformRole() {
        return Optional.ofNullable(platformRole);
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
