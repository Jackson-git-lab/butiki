package ci.butiki.commerce.tenancy;

import java.security.SecureRandom;
import java.util.UUID;

/**
 * Identifiants UUID version 7 (RFC 9562) : 48 bits d'horodatage en millisecondes puis de l'aléatoire.
 *
 * <p>Utile quand l'identifiant doit exister avant l'écriture, comme celui d'une boutique : la Row-Level Security
 * n'accepte la ligne que si elle appartient à la boutique courante, qu'il faut donc connaître à l'avance.
 */
public final class Ids {

    private static final SecureRandom RANDOM = new SecureRandom();

    private Ids() {}

    public static UUID next() {
        long millis = System.currentTimeMillis();
        long high = (millis << 16) | 0x7000L | (RANDOM.nextInt() & 0x0FFFL);
        long low = (RANDOM.nextLong() & 0x3FFF_FFFF_FFFF_FFFFL) | 0x8000_0000_0000_0000L;
        return new UUID(high, low);
    }
}
