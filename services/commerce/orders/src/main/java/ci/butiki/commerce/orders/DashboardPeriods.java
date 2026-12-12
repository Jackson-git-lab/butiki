package ci.butiki.commerce.orders;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;

/**
 * Bornes des « ventes du jour » et « de la semaine » de l'accueil, calculées dans le fuseau du pays de la boutique :
 * un commerçant d'Abidjan et un autre de Kampala (UTC+3) n'ont pas la même journée au même instant.
 *
 * <p>Le jour commence à minuit local (les changements d'heure éventuels sont ceux du fuseau, pas 24 h fixes) ; la
 * semaine commence le lundi à minuit local et va jusqu'à maintenant.
 *
 * @param dayStart premier instant du jour courant (inclus)
 * @param weekStart premier instant de la semaine courante (inclus)
 */
record DashboardPeriods(Instant dayStart, Instant weekStart) {

    static DashboardPeriods of(Clock clock, ZoneId zone) {
        LocalDate today = LocalDate.now(clock.withZone(zone));
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return new DashboardPeriods(
                today.atStartOfDay(zone).toInstant(), monday.atStartOfDay(zone).toInstant());
    }
}
