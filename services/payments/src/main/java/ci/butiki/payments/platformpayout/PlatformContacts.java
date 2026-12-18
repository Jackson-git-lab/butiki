package ci.butiki.payments.platformpayout;

import ci.butiki.payments.account.PlatformAccounts;
import ci.butiki.payments.jeko.JekoException;
import ci.butiki.payments.jeko.JekoMerchant;
import ci.butiki.payments.jeko.NewContact;
import ci.butiki.payments.jeko.PaymentMethod;
import ci.butiki.payments.secrets.NumberFingerprint;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Contact Wave de Butiki chez Jèko, destination unique des virements. Créé une fois ; si le numéro configuré change
 * (clé volée, erreur de saisie), les virements sont retenus pendant la durée de retenue, avec une alerte, avant que le
 * nouveau contact soit créé.
 */
@Component
class PlatformContacts {

    private static final Logger LOG = LoggerFactory.getLogger(PlatformContacts.class);
    private static final String NAME = "Butiki";

    /** Ce qu'on peut faire de la destination aujourd'hui. */
    sealed interface Destination {}

    /** Les virements peuvent partir vers ce contact. */
    record Ready(String contactId) implements Destination {}

    /** Numéro changé : rien ne part avant {@code until}. */
    record Held(Instant until) implements Destination {}

    /** Pas de numéro configuré, ou Jèko n'a pas créé le contact : réessayer plus tard. */
    record Unavailable() implements Destination {}

    private final PlatformAccounts accounts;
    private final PlatformPayoutStore store;
    private final JekoMerchant jeko;
    private final NumberFingerprint fingerprint;
    private final PlatformPayoutProperties settings;
    private final Clock clock;

    PlatformContacts(
            PlatformAccounts accounts,
            PlatformPayoutStore store,
            JekoMerchant jeko,
            NumberFingerprint fingerprint,
            PlatformPayoutProperties settings,
            Clock clock) {
        this.accounts = accounts;
        this.store = store;
        this.jeko = jeko;
        this.fingerprint = fingerprint;
        this.settings = settings;
        this.clock = clock;
    }

    Destination resolve(String country) {
        Optional<PlatformAccounts.Platform> platform = accounts.find(country);
        Optional<String> number = accounts.payoutNumber(country);
        if (platform.isEmpty() || number.isEmpty()) {
            return new Unavailable();
        }
        String hash = fingerprint.of(number.get());
        Instant now = clock.instant();
        var account = store.account(country);
        if (account.isEmpty()) {
            return create(platform.get(), number.get(), hash, null);
        }
        var current = account.get();
        if (current.numberHash().equals(hash)) {
            if (current.holdUntil() != null && !store.updateAccount(current, current.contactId(), hash, null)) {
                return new Unavailable();
            }
            return new Ready(current.contactId());
        }
        if (current.holdUntil() == null) {
            Instant until = now.plus(settings.contactHold());
            if (store.updateAccount(current, current.contactId(), current.numberHash(), until)) {
                LOG.error("Le numéro Wave de Butiki ({}) a changé : virements retenus jusqu'au {}", country, until);
            }
            return new Held(until);
        }
        if (now.isBefore(current.holdUntil())) {
            return new Held(current.holdUntil());
        }
        return create(platform.get(), number.get(), hash, current);
    }

    private Destination create(
            PlatformAccounts.Platform platform, String number, String hash, PlatformPayoutStore.Account previous) {
        String contactId;
        try {
            contactId = jeko.createContact(platform.key(), new NewContact(NAME, PaymentMethod.WAVE, number))
                    .id();
        } catch (JekoException e) {
            LOG.error("Contact Wave de Butiki ({}) non créé : {}", platform.country(), e.getMessage());
            return new Unavailable();
        }
        boolean saved = previous == null
                ? store.insertAccount(platform.country(), contactId, hash)
                : store.updateAccount(previous, contactId, hash, null);
        if (saved && previous != null) {
            LOG.error("Nouveau contact Wave de Butiki ({}) créé : virements repris", platform.country());
        }
        // Perdu face à une autre instance : on relira son résultat au prochain passage.
        return saved ? new Ready(contactId) : new Unavailable();
    }
}
