package ci.butiki.commerce.audit;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

/** Reprise après la dernière ligne lue : sa date, puis son identifiant pour les dates égales. */
public record AuditCursor(Instant at, UUID id) {

    private static final Instant END = Instant.parse("9999-01-01T00:00:00Z");
    private static final UUID HIGHEST = new UUID(-1L, -1L);

    /** Sans date, depuis la ligne la plus récente ; sans identifiant, tout ce qui précède la date. */
    public static AuditCursor of(Instant before, UUID beforeId) {
        if (before == null) {
            return new AuditCursor(END, HIGHEST);
        }
        return new AuditCursor(before, beforeId == null ? new UUID(0, 0) : beforeId);
    }

    public Timestamp timestamp() {
        return Timestamp.from(at);
    }
}
