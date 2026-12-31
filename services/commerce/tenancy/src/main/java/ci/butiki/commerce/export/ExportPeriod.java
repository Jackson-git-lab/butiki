package ci.butiki.commerce.export;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * Période d'un export : des jours entiers du fuseau de la boutique, bornes comprises, jamais dans le futur et d'au
 * plus {@value #MAX_DAYS} jours.
 */
public record ExportPeriod(LocalDate from, LocalDate to) {

    public static final int MAX_DAYS = 366;

    /**
     * @param today aujourd'hui, à l'heure de la boutique
     * @throws ExportRejectedException période inversée, dans le futur ou trop longue
     */
    public static ExportPeriod of(LocalDate from, LocalDate to, LocalDate today) {
        if (from.isAfter(to) || to.isAfter(today) || ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) {
            throw ExportRejectedException.invalidPeriod();
        }
        return new ExportPeriod(from, to);
    }

    /** Premier instant de la période (inclus), à minuit dans {@code zone}. */
    public Instant start(ZoneId zone) {
        return from.atStartOfDay(zone).toInstant();
    }

    /** Premier instant qui suit la période (exclu). */
    public Instant end(ZoneId zone) {
        return to.plusDays(1).atStartOfDay(zone).toInstant();
    }
}
