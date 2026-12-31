package ci.butiki.identity.privacy;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.stereotype.Component;

/**
 * La jauge {@code butiki_identity_privacy_deletions_overdue} compte les suppressions de compte demandées depuis trop
 * longtemps et pas encore faites : la loi laisse 30 jours, l'alerte part à 20.
 */
@Component
class DeletionMetrics implements MeterBinder {

    private final AccountDeletions deletions;

    DeletionMetrics(AccountDeletions deletions) {
        this.deletions = deletions;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder("butiki.identity.privacy.deletions.overdue", deletions, AccountDeletions::overdue)
                .description("Demandes de suppression en retard")
                .register(registry);
    }
}
