package ci.butiki.identity.consent;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consentements marketing d'un compte. Ils sont explicites : sans ligne, rien n'est consenti, et chaque canal se
 * donne ou se retire séparément, à tout moment.
 */
@Service
public class Consents {

    /** État d'un canal ; {@code changedAt} est vide tant que le compte ne s'est jamais prononcé. */
    public record State(boolean granted, Instant changedAt) {}

    private final AccountConsentRepository repository;
    private final Clock clock;

    Consents(AccountConsentRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Map<ConsentChannel, State> of(UUID accountId) {
        Map<ConsentChannel, State> states = new EnumMap<>(ConsentChannel.class);
        for (ConsentChannel channel : ConsentChannel.values()) {
            states.put(channel, new State(false, null));
        }
        repository
                .findByAccountId(accountId)
                .forEach(c -> states.put(c.getChannel(), new State(c.isGranted(), c.getChangedAt())));
        return states;
    }

    /** Fixe les canaux donnés (les autres ne changent pas) et rend l'état complet. */
    @Transactional
    public Map<ConsentChannel, State> update(UUID accountId, Map<ConsentChannel, Boolean> changes) {
        Instant now = clock.instant();
        changes.forEach((channel, granted) -> {
            AccountConsentId id = new AccountConsentId(accountId, channel);
            repository
                    .findById(id)
                    .ifPresentOrElse(
                            existing -> existing.set(granted, now),
                            () -> repository.save(new AccountConsent(accountId, channel, granted, now)));
        });
        repository.flush();
        return of(accountId);
    }
}
