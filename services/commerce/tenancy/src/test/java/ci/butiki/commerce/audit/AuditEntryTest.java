package ci.butiki.commerce.audit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuditEntryTest {

    private static final Instant NOON = Instant.parse("2027-01-01T12:00:00Z");

    private static AuditEntry entry(Instant at, String id) {
        return new AuditEntry(UUID.fromString(id), at, "PLAN", "ACTIVATED", null, null, null, null);
    }

    @Test
    void keepsTheNewestAndOrdersEqualDatesLikeTheDatabase() {
        var low = entry(NOON, "10000000-0000-0000-0000-000000000000");
        var high = entry(NOON, "f0000000-0000-0000-0000-000000000000");
        var older = entry(NOON.minusSeconds(1), "ffffffff-0000-0000-0000-000000000000");

        assertThat(AuditEntry.newest(List.of(older, low, high), 2)).containsExactly(high, low);
    }

    @Test
    void startsFromTheNewestWithoutADate() {
        assertThat(AuditCursor.of(null, null).at()).isAfter(NOON);
        assertThat(AuditCursor.of(NOON, null).id()).isEqualTo(new UUID(0, 0));
        assertThat(AuditCursor.of(NOON, UUID.fromString("10000000-0000-0000-0000-000000000000"))
                        .timestamp()
                        .toInstant())
                .isEqualTo(NOON);
    }
}
