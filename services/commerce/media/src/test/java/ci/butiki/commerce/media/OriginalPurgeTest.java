package ci.butiki.commerce.media;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OriginalPurgeTest {

    private final Instant now = Instant.parse("2026-12-10T10:00:00Z");
    private final InMemoryMediaStorage storage = new InMemoryMediaStorage();
    private final OriginalPurge purge = new OriginalPurge(storage, Clock.fixed(now, ZoneOffset.UTC));

    @Test
    void erasesOldOriginalsOnly() {
        String base = "shops/" + UUID.randomUUID() + "/media/";
        String old = put(base + UUID.randomUUID() + "/original", Duration.ofDays(2));
        String recent = put(base + UUID.randomUUID() + "/original", Duration.ofHours(1));
        String size = put(base + UUID.randomUUID() + "/v1/320.webp", Duration.ofDays(2));

        assertThat(purge.purge()).isEqualTo(1);
        assertThat(storage.files).containsOnlyKeys(recent, size).doesNotContainKey(old);
    }

    private String put(String key, Duration age) {
        storage.files.put(key, new byte[] {1});
        storage.writtenAt.put(key, now.minus(age));
        return key;
    }
}
