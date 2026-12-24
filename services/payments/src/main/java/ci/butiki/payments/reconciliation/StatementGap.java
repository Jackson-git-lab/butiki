package ci.butiki.payments.reconciliation;

import ci.butiki.payments.jeko.StatementLine.Movement;
import java.time.Instant;

/**
 * Écart entre un relevé de Jèko et les mouvements de Butiki. Montants en unités mineures.
 *
 * @param key ce qui désigne l'écart d'un passage à l'autre
 * @param amount montant connu de Butiki, {@code null} si le mouvement lui est inconnu
 * @param providerAmount montant du relevé, {@code null} si Jèko ne le connaît pas
 * @param movementAt date du mouvement, qui dit jusqu'où relire pour le revoir
 */
record StatementGap(
        Kind kind,
        String key,
        Movement movement,
        String reference,
        String transactionId,
        Long amount,
        Long providerAmount,
        String currency,
        Instant movementAt) {

    enum Kind {
        /** Argent bougé chez Jèko sans aucune trace ici. */
        UNKNOWN_HERE,
        /** Réussi chez Jèko, pas ici. */
        NOT_SUCCEEDED_HERE,
        /** Réussi ici, absent du relevé. */
        MISSING_AT_PROVIDER,
        /** Réussi ici, en attente ou échoué chez Jèko. */
        NOT_SUCCEEDED_AT_PROVIDER,
        /** Montant ou devise différents. */
        AMOUNT,
        /** Deux mouvements réussis pour un seul attendu. */
        DUPLICATE
    }
}
