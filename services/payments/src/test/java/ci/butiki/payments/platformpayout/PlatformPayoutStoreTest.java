package ci.butiki.payments.platformpayout;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class PlatformPayoutStoreTest {

    private static List<List<Integer>> split(List<Integer> amounts, long max) {
        return PlatformPayoutStore.split(amounts, max, Integer::longValue);
    }

    @Test
    void aTotalAboveTheMaximumIsSplitInOrder() {
        assertThat(split(List.of(10, 10, 10, 5, 20, 1), 25))
                .containsExactly(List.of(10, 10), List.of(10, 5), List.of(20, 1));
    }

    @Test
    void aPartMayReachTheMaximumExactly() {
        assertThat(split(List.of(10, 15, 25), 25)).containsExactly(List.of(10, 15), List.of(25));
    }

    @Test
    void nothingToSweepGivesNoPart() {
        assertThat(split(List.of(), 25)).isEmpty();
    }

    @Test
    void aSingleBigLineStillGetsItsOwnPart() {
        assertThat(split(List.of(5, 40, 5), 25)).containsExactly(List.of(5), List.of(40), List.of(5));
    }
}
