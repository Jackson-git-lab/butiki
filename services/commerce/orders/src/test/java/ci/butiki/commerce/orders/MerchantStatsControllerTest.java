package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.orders.StatsPeriod.Granularity;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

class MerchantStatsControllerTest {

    @Test
    void passesThePeriodToTheService() {
        var stats = mock(MerchantStats.class);
        var from = LocalDate.parse("2026-12-01");
        var to = LocalDate.parse("2026-12-07");
        var expected = mock(StatsResponse.class);
        when(stats.get(null, from, to, Granularity.WEEK)).thenReturn(expected);

        assertThat(new MerchantStatsController(stats).getStats(UUID.randomUUID(), null, from, to, Granularity.WEEK))
                .isSameAs(expected);
    }

    @Test
    void badPeriodsAreAnsweredWithAStableCode() {
        var errors = new StatsErrors();

        for (var response : new org.springframework.http.ResponseEntity[] {
            errors.rejected(new StatsRejectedException("period")),
            errors.unreadable(mock(MethodArgumentTypeMismatchException.class))
        }) {
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(((org.springframework.http.ProblemDetail) response.getBody()).getProperties())
                    .containsEntry("code", "stats.invalid-period");
        }
    }
}
