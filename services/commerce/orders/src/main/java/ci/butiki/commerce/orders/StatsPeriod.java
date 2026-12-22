package ci.butiki.commerce.orders;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

/**
 * Période des statistiques : des jours entiers du fuseau de la boutique, bornes comprises, jamais dans le futur et
 * d'au plus {@value #MAX_DAYS} jours, pour qu'aucune requête ne soit sans limite.
 *
 * @param from premier jour (inclus)
 * @param to dernier jour (inclus)
 */
record StatsPeriod(LocalDate from, LocalDate to, Granularity granularity) {

    /** Plus longue période demandée, en jours. */
    static final int MAX_DAYS = 366;

    /** Durées proposées d'un clic ; toute autre période passe par des dates. */
    static final List<Integer> PRESET_DAYS = List.of(7, 30, 90);

    private static final int DEFAULT_DAYS = 30;
    private static final int DAILY_UP_TO = 31;
    private static final int WEEKLY_UP_TO = 180;

    /** Découpage de la courbe : un point par jour, par semaine (du lundi) ou par mois. */
    enum Granularity {
        DAY("day"),
        WEEK("week"),
        MONTH("month");

        private final String sqlUnit;

        Granularity(String sqlUnit) {
            this.sqlUnit = sqlUnit;
        }

        /** Unité de {@code date_trunc}. */
        String sqlUnit() {
            return sqlUnit;
        }

        LocalDate startOf(LocalDate day) {
            return switch (this) {
                case DAY -> day;
                case WEEK -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                case MONTH -> day.withDayOfMonth(1);
            };
        }

        LocalDate next(LocalDate start) {
            return switch (this) {
                case DAY -> start.plusDays(1);
                case WEEK -> start.plusWeeks(1);
                case MONTH -> start.plusMonths(1);
            };
        }
    }

    /**
     * @param days 7, 30 ou 90 jours se terminant aujourd'hui ; exclusif avec {@code from} et {@code to}
     * @param today aujourd'hui, à l'heure de la boutique
     * @throws IllegalArgumentException si la demande est incohérente, dans le futur ou trop longue
     */
    static StatsPeriod of(Integer days, LocalDate from, LocalDate to, Granularity requested, LocalDate today) {
        LocalDate start;
        LocalDate end;
        if (from != null || to != null) {
            if (days != null || from == null || to == null) {
                throw new IllegalArgumentException("period");
            }
            start = from;
            end = to;
        } else {
            int length = days == null ? DEFAULT_DAYS : days;
            if (!PRESET_DAYS.contains(length)) {
                throw new IllegalArgumentException("days");
            }
            end = today;
            start = today.minusDays(length - 1L);
        }
        if (start.isAfter(end) || end.isAfter(today) || ChronoUnit.DAYS.between(start, end) + 1 > MAX_DAYS) {
            throw new IllegalArgumentException("period");
        }
        long length = ChronoUnit.DAYS.between(start, end) + 1;
        Granularity granularity = requested != null
                ? requested
                : length <= DAILY_UP_TO
                        ? Granularity.DAY
                        : length <= WEEKLY_UP_TO ? Granularity.WEEK : Granularity.MONTH;
        return new StatsPeriod(start, end, granularity);
    }

    long lengthInDays() {
        return ChronoUnit.DAYS.between(from, to) + 1;
    }

    /** La période de même durée qui précède celle-ci, sans trou ni chevauchement. */
    StatsPeriod previous() {
        long length = lengthInDays();
        return new StatsPeriod(from.minusDays(length), from.minusDays(1), granularity);
    }

    /** Premier instant de la période (inclus), à minuit dans {@code zone}. */
    Instant start(ZoneId zone) {
        return from.atStartOfDay(zone).toInstant();
    }

    /** Premier instant qui suit la période (exclu). */
    Instant end(ZoneId zone) {
        return to.plusDays(1).atStartOfDay(zone).toInstant();
    }

    /** Début de chaque point de la courbe, y compris ceux sans vente. */
    List<LocalDate> buckets() {
        List<LocalDate> buckets = new ArrayList<>();
        for (LocalDate day = granularity.startOf(from); !day.isAfter(to); day = granularity.next(day)) {
            buckets.add(day);
        }
        return buckets;
    }
}
