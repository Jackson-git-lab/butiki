package ci.butiki.identity.consent;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Consentement d'un compte aux messages promotionnels d'un canal, avec la date de son dernier changement. */
@Entity
@Table(name = "account_consents", schema = "identity")
@IdClass(AccountConsentId.class)
public class AccountConsent {

    @Id
    private UUID accountId;

    @Id
    @Enumerated(EnumType.STRING)
    private ConsentChannel channel;

    private boolean granted;
    private Instant changedAt;

    protected AccountConsent() {}

    AccountConsent(UUID accountId, ConsentChannel channel, boolean granted, Instant now) {
        this.accountId = accountId;
        this.channel = channel;
        this.granted = granted;
        this.changedAt = now;
    }

    /** Change le consentement ; la date ne bouge que si la valeur change. */
    void set(boolean granted, Instant now) {
        if (this.granted != granted) {
            this.granted = granted;
            this.changedAt = now;
        }
    }

    public ConsentChannel getChannel() {
        return channel;
    }

    public boolean isGranted() {
        return granted;
    }

    public Instant getChangedAt() {
        return changedAt;
    }
}
