package ci.butiki.payments.review;

import java.util.UUID;

/**
 * Ligne à écrire dans {@code payments.transfer_reviews}.
 *
 * @param shopId {@code null} pour un virement vers Butiki
 * @param reference essai examiné
 * @param providerTransferId identifiant vérifié auprès de Jèko, ou {@code null}
 */
public record TransferReview(
        TransferKind kind,
        UUID shopId,
        UUID targetId,
        ReviewDecision decision,
        Observed observed,
        String reference,
        String providerTransferId,
        String reason,
        Reviewer reviewer) {}
