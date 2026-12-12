package ci.butiki.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class UuidV7Test {

    @Test
    void hasVersion7AndFollowsTime() {
        var earlier = UuidV7.at(Instant.parse("2026-12-01T10:00:00Z"));
        var later = UuidV7.at(Instant.parse("2026-12-01T10:00:01Z"));

        assertThat(earlier.version()).isEqualTo(7);
        assertThat(earlier.variant()).isEqualTo(2);
        assertThat(earlier.toString()).isLessThan(later.toString());
        assertThat(UuidV7.next()).isNotEqualTo(UuidV7.next());
    }
}
