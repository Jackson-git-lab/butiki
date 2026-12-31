package ci.butiki.identity.privacy;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Fait avancer les suppressions de compte. Plusieurs instances se départagent par le verrou de la demande. */
@Component
class DeletionJob {

    private final AccountDeletions deletions;

    DeletionJob(AccountDeletions deletions) {
        this.deletions = deletions;
    }

    @Scheduled(
            fixedDelayString = "${butiki.privacy.deletion-interval:1h}",
            initialDelayString = "${butiki.privacy.deletion-interval:1h}")
    void run() {
        deletions.advance();
    }

    @Scheduled(cron = "${butiki.privacy.purge-cron}")
    void purge() {
        deletions.purge();
    }
}
