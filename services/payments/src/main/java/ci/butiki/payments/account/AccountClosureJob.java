package ci.butiki.payments.account;

import java.time.Clock;
import java.time.Period;
import java.time.ZoneOffset;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Reprend les fermetures de compte en attente et efface les empreintes au terme de leur conservation. */
@Component
class AccountClosureJob {

    private final AccountClosures closures;
    private final AccountClosureStore store;
    private final Period fingerprintRetention;
    private final Clock clock;

    AccountClosureJob(
            AccountClosures closures,
            AccountClosureStore store,
            @Value("${butiki.privacy.fingerprint-retention:3y}") Period fingerprintRetention,
            Clock clock) {
        if (fingerprintRetention.isNegative() || fingerprintRetention.isZero()) {
            throw new IllegalStateException("butiki.privacy.fingerprint-retention : durée positive attendue");
        }
        this.closures = closures;
        this.store = store;
        this.fingerprintRetention = fingerprintRetention;
        this.clock = clock;
    }

    @Scheduled(
            fixedDelayString = "${butiki.payments.closure.poll-delay:1m}",
            initialDelayString = "${butiki.payments.closure.poll-delay:1m}")
    void processDue() {
        closures.processDue();
    }

    @Scheduled(fixedDelayString = "24h", initialDelayString = "5m")
    void purge() {
        store.purgeFingerprints(clock.instant()
                .atZone(ZoneOffset.UTC)
                .minus(fingerprintRetention)
                .toInstant());
    }
}
