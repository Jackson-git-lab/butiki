package ci.butiki.notifications;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.UUID;

/** Identifiants UUID v7 : ordonnés dans le temps (docs/donnees.md). */
public final class UuidV7 {

    private static final SecureRandom RANDOM = new SecureRandom();

    private UuidV7() {}

    public static UUID next() {
        return at(Instant.now());
    }

    static UUID at(Instant instant) {
        long millis = instant.toEpochMilli();
        long high = (millis << 16) | 0x7000L | (RANDOM.nextLong() & 0x0FFFL);
        long low = (RANDOM.nextLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
        return new UUID(high, low);
    }
}
