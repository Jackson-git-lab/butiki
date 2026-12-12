package ci.butiki.jekosim;

/** Montant en centimes, comme dans toute l'API Jèko (1 XOF = 100). */
public record Money(long amount, String currency) {

    public static Money xof(long cents) {
        return new Money(cents, "XOF");
    }

    /** Commission au pourcentage, arrondie au franc supérieur. */
    static long fee(long cents, int bps) {
        return Math.ceilDiv(cents * bps, 1_000_000L) * 100;
    }
}
