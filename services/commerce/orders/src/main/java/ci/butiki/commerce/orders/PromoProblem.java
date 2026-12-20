package ci.butiki.commerce.orders;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Pourquoi un code promo n'est pas appliqué. Un code inconnu et un code désactivé donnent le même motif, pour ne pas
 * révéler quels codes existent.
 *
 * @param minOrderAmount sous-total minimum à atteindre, seulement pour {@link Reason#MIN_NOT_REACHED}
 */
public record PromoProblem(
        Reason reason,
        @JsonInclude(JsonInclude.Include.NON_NULL) Long minOrderAmount) {

    public enum Reason {
        INVALID("invalid"),
        NOT_STARTED("not-started"),
        EXPIRED("expired"),
        MIN_NOT_REACHED("min-not-reached"),
        EXHAUSTED("exhausted"),
        /** Plafond par client atteint ; vérifié seulement à la commande, quand le numéro est connu. */
        CUSTOMER_LIMIT("customer-limit");

        private final String wire;

        Reason(String wire) {
            this.wire = wire;
        }

        @JsonValue
        public String wire() {
            return wire;
        }
    }

    static PromoProblem of(Reason reason) {
        return new PromoProblem(reason, null);
    }
}
