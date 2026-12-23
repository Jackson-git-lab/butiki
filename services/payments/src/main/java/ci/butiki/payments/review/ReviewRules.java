package ci.butiki.payments.review;

import ci.butiki.payments.jeko.OperationStatus;
import ci.butiki.payments.review.ReviewRejectedException.Reason;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Component;

/**
 * Ce qui rend une décision acceptable, pour les trois types de transfert. L'équipe constate un fait, elle ne le décrète
 * pas : ce que Jèko contredit ou ne permet pas de savoir est refusé.
 */
@Component
public class ReviewRules {

    private final ReviewProperties settings;
    private final Clock clock;

    ReviewRules(ReviewProperties settings, Clock clock) {
        this.settings = settings;
        this.clock = clock;
    }

    /**
     * Avant de lire Jèko : un transfert récent peut ne pas encore y apparaître. Chaque renvoi a pu être celui qui a
     * créé le transfert, l'âge se compte donc depuis le dernier.
     *
     * @param lastSentAt dernier envoi, ou {@code null} s'il n'a pas été noté
     */
    public void checkAge(ReviewRequest request, Instant attemptStartedAt, Instant lastSentAt) {
        Instant since = lastSentAt == null ? attemptStartedAt : lastSentAt;
        if (request.decision() == ReviewDecision.NOT_SENT
                && (since == null || clock.instant().isBefore(since.plus(settings.notSentAfter())))) {
            throw new ReviewRejectedException(Reason.TOO_EARLY);
        }
    }

    /**
     * @param complete Jèko a répondu : sans statut, sa liste a été lue en entier
     * @param mismatched un transfert a été lu, mais ce n'est pas celui de l'ordre
     * @param status {@code null} si le transfert n'a pas été trouvé ou lu
     * @throws ReviewRejectedException la réponse de Jèko ne permet pas cette décision
     */
    public Observed judge(ReviewRequest request, boolean complete, boolean mismatched, OperationStatus status) {
        boolean notSent = request.decision() == ReviewDecision.NOT_SENT;
        if (mismatched) {
            throw new ReviewRejectedException(notSent ? Reason.TRANSFER_FOUND : Reason.TRANSFER_MISMATCH);
        }
        if (!complete) {
            throw new ReviewRejectedException(Reason.PROVIDER_UNAVAILABLE);
        }
        if (notSent && status != null) {
            throw new ReviewRejectedException(Reason.TRANSFER_FOUND);
        }
        return Observed.of(status);
    }
}
