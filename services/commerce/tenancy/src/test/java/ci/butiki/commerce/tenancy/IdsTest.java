package ci.butiki.commerce.tenancy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;

class IdsTest {

    @Test
    void generatesVersion7Ids() {
        UUID id = Ids.next();

        assertThat(id.version()).isEqualTo(7);
        assertThat(id.variant()).isEqualTo(2);
        // Les 48 premiers bits sont l'heure en millisecondes.
        assertThat(id.getMostSignificantBits() >>> 16).isCloseTo(System.currentTimeMillis(), Offset.offset(5_000L));
    }

    @Test
    void idsAreUniqueAndOrderedInTime() throws InterruptedException {
        UUID first = Ids.next();
        Thread.sleep(2);
        UUID second = Ids.next();

        assertThat(second).isNotEqualTo(first);
        assertThat(second.toString()).isGreaterThan(first.toString());
    }
}
