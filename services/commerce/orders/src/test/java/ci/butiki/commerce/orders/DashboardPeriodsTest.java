package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class DashboardPeriodsTest {

    private static final ZoneId ABIDJAN = ZoneId.of("Africa/Abidjan");
    private static final ZoneId KAMPALA = ZoneId.of("Africa/Kampala");

    private static DashboardPeriods at(String instant, ZoneId zone) {
        return DashboardPeriods.of(Clock.fixed(Instant.parse(instant), ZoneOffset.UTC), zone);
    }

    @Test
    void theDayStartsAtLocalMidnightAndTheWeekOnMonday() {
        // Jeudi 10 décembre 2026, 10 h à Abidjan (UTC).
        var periods = at("2026-12-10T10:00:00Z", ABIDJAN);

        assertThat(periods.dayStart()).isEqualTo(Instant.parse("2026-12-10T00:00:00Z"));
        assertThat(periods.weekStart()).isEqualTo(Instant.parse("2026-12-07T00:00:00Z"));
    }

    @Test
    void theSameInstantFallsOnTheNextDayInAnEarlierTimeZone() {
        // 22 h 30 UTC le lundi : déjà mardi 1 h 30 à Kampala (UTC+3), mais toujours lundi à Abidjan.
        var abidjan = at("2026-12-07T22:30:00Z", ABIDJAN);
        var kampala = at("2026-12-07T22:30:00Z", KAMPALA);

        assertThat(abidjan.dayStart()).isEqualTo(Instant.parse("2026-12-07T00:00:00Z"));
        assertThat(abidjan.weekStart()).isEqualTo(Instant.parse("2026-12-07T00:00:00Z"));
        assertThat(kampala.dayStart()).isEqualTo(Instant.parse("2026-12-07T21:00:00Z"));
        assertThat(kampala.weekStart()).isEqualTo(Instant.parse("2026-12-06T21:00:00Z"));
    }

    @Test
    void mondayMidnightBelongsToTheNewWeekAndSundayToTheOldOne() {
        var monday = at("2026-12-07T00:00:00Z", ABIDJAN);
        var sunday = at("2026-12-13T23:59:59Z", ABIDJAN);

        assertThat(monday.dayStart()).isEqualTo(monday.weekStart()).isEqualTo(Instant.parse("2026-12-07T00:00:00Z"));
        assertThat(sunday.weekStart()).isEqualTo(Instant.parse("2026-12-07T00:00:00Z"));
        assertThat(sunday.dayStart()).isEqualTo(Instant.parse("2026-12-13T00:00:00Z"));
    }

    @Test
    void aLateEveningInAWesternZoneStillBelongsToThePreviousUtcDay() {
        // 0 h 30 UTC le mardi : encore lundi soir à l’ouest de Greenwich.
        var periods = at("2026-12-08T00:30:00Z", ZoneId.of("America/Bogota"));

        assertThat(periods.dayStart()).isEqualTo(Instant.parse("2026-12-07T05:00:00Z"));
        assertThat(periods.weekStart()).isEqualTo(Instant.parse("2026-12-07T05:00:00Z"));
    }
}
