package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.commerce.orders.StatsPeriod.Granularity;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

class StatsPeriodTest {

    private static final LocalDate TODAY = LocalDate.parse("2026-12-10");

    @Test
    void defaultsToTheLastThirtyDaysCountedDayByDay() {
        var period = StatsPeriod.of(null, null, null, null, TODAY);

        assertThat(period.from()).isEqualTo(LocalDate.parse("2026-11-11"));
        assertThat(period.to()).isEqualTo(TODAY);
        assertThat(period.lengthInDays()).isEqualTo(30);
        assertThat(period.granularity()).isEqualTo(Granularity.DAY);
    }

    @Test
    void presetsAreSevenThirtyAndNinetyDays() {
        assertThat(StatsPeriod.of(7, null, null, null, TODAY).from()).isEqualTo(LocalDate.parse("2026-12-04"));
        assertThat(StatsPeriod.of(90, null, null, null, TODAY).granularity()).isEqualTo(Granularity.WEEK);
        assertThatThrownBy(() -> StatsPeriod.of(15, null, null, null, TODAY))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void customPeriodNeedsBothDatesAndStaysBounded() {
        var from = LocalDate.parse("2026-08-12");
        assertThat(StatsPeriod.of(null, from, TODAY, null, TODAY).granularity()).isEqualTo(Granularity.WEEK);
        assertThat(StatsPeriod.of(null, from.minusYears(1), from.minusYears(1).plusDays(365), null, TODAY)
                        .lengthInDays())
                .isEqualTo(366);
        assertThat(StatsPeriod.of(null, LocalDate.parse("2025-01-01"), LocalDate.parse("2025-12-31"), null, TODAY)
                        .granularity())
                .isEqualTo(Granularity.MONTH);

        assertThatThrownBy(() -> StatsPeriod.of(null, from, null, null, TODAY))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> StatsPeriod.of(30, from, TODAY, null, TODAY))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> StatsPeriod.of(null, TODAY, from, null, TODAY))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> StatsPeriod.of(null, from, TODAY.plusDays(1), null, TODAY))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> StatsPeriod.of(null, TODAY.minusDays(366), TODAY, null, TODAY))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void previousPeriodHasTheSameLengthAndTouchesTheCurrentOne() {
        var previous = StatsPeriod.of(7, null, null, null, TODAY).previous();

        assertThat(previous.from()).isEqualTo(LocalDate.parse("2026-11-27"));
        assertThat(previous.to()).isEqualTo(LocalDate.parse("2026-12-03"));
        assertThat(previous.lengthInDays()).isEqualTo(7);
    }

    @Test
    void boundsAreMidnightsOfTheShopTimeZone() {
        var period = StatsPeriod.of(7, null, null, null, TODAY);
        var kampala = ZoneId.of("Africa/Kampala");

        assertThat(period.start(kampala)).isEqualTo(Instant.parse("2026-12-03T21:00:00Z"));
        assertThat(period.end(kampala)).isEqualTo(Instant.parse("2026-12-10T21:00:00Z"));
    }

    @Test
    void bucketsStartOnMondaysAndFirstsOfTheMonth() {
        var weeks = new StatsPeriod(LocalDate.parse("2026-12-02"), TODAY, Granularity.WEEK);
        var months = new StatsPeriod(LocalDate.parse("2026-10-15"), TODAY, Granularity.MONTH);
        var days = new StatsPeriod(LocalDate.parse("2026-12-08"), TODAY, Granularity.DAY);

        assertThat(weeks.buckets()).containsExactly(LocalDate.parse("2026-11-30"), LocalDate.parse("2026-12-07"));
        assertThat(months.buckets())
                .isEqualTo(List.of(
                        LocalDate.parse("2026-10-01"), LocalDate.parse("2026-11-01"), LocalDate.parse("2026-12-01")));
        assertThat(days.buckets()).hasSize(3);
    }
}
