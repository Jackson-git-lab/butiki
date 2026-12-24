package ci.butiki.payments.review;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.regex.Pattern;

/** Décision demandée sur un transfert au sort incertain. */
public record ReviewRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ReviewDecision decision,

        @Schema(
                nullable = true,
                description = "CHECK seulement : identifiant du transfert lu dans le tableau de bord de Jèko")
        String providerTransferId,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                minLength = 3,
                maxLength = 500,
                description = "Sans donnée personnelle")
        String reason) {

    private static final Pattern TRANSFER_ID = Pattern.compile("[A-Za-z0-9_-]{1,100}");

    public ReviewRequest {
        providerTransferId =
                providerTransferId == null || providerTransferId.isBlank() ? null : providerTransferId.strip();
    }

    /**
     * Vérifie la demande avant tout appel à Jèko.
     *
     * @throws ReviewRejectedException décision absente, motif ou identifiant invalide
     */
    public ReviewRequest checked() {
        if (decision == null || (decision == ReviewDecision.NOT_SENT && providerTransferId != null)) {
            throw new ReviewRejectedException(ReviewRejectedException.Reason.INVALID_DECISION);
        }
        if (providerTransferId != null
                && !TRANSFER_ID.matcher(providerTransferId).matches()) {
            throw new ReviewRejectedException(ReviewRejectedException.Reason.TRANSFER_MISMATCH);
        }
        return new ReviewRequest(decision, providerTransferId, reason(reason));
    }

    /** Motif nettoyé, de 3 à 500 caractères. */
    public static String reason(String text) {
        String reason = text == null ? "" : text.strip();
        int length = reason.codePointCount(0, reason.length());
        if (length < 3 || length > 500) {
            throw new ReviewRejectedException(ReviewRejectedException.Reason.INVALID_REASON);
        }
        return reason;
    }
}
