package ci.butiki.payments.jeko;

import java.time.Instant;

/**
 * Ligne du relevé d'un magasin : un encaissement ou un transfert.
 *
 * @param reference repère donné par Butiki ; {@code null} pour un mouvement fait sans lui
 */
public record StatementLine(
        String id, Movement type, OperationStatus status, Money amount, String reference, Instant createdAt) {

    public enum Movement {
        PAYMENT,
        TRANSFER
    }
}
