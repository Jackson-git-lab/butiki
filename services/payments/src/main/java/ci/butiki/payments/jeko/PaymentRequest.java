package ci.butiki.payments.jeko;

import java.net.URI;

/**
 * Demande de paiement vue par Jèko.
 *
 * @param redirectUrl page de paiement, déjà contrôlée (hôte autorisé) ; peut manquer à la relecture
 * @param transaction présente quand le paiement a eu lieu
 */
public record PaymentRequest(
        String id,
        String reference,
        OperationStatus status,
        URI redirectUrl,
        String errorReason,
        Transaction transaction) {}
