package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.export.ExportPeriod;
import ci.butiki.commerce.export.ExportRejectedException;
import ci.butiki.commerce.export.ExportSheet;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.PlanLimits;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopCountries;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Export comptable des factures d'abonnement de la boutique courante, depuis l'instantané pris à l'émission. */
@Service
class InvoiceExport {

    private final JdbcTemplate jdbc;
    private final PlanLimits limits;
    private final ShopCountries countries;
    private final Clock clock;

    InvoiceExport(JdbcTemplate jdbc, PlanLimits limits, ShopCountries countries, Clock clock) {
        this.jdbc = jdbc;
        this.limits = limits;
        this.countries = countries;
        this.clock = clock;
    }

    /**
     * @throws ExportRejectedException offre sans export comptable, période invalide ou trop de lignes
     */
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> export(LocalDate from, LocalDate to, String language) {
        UUID shopId = ShopContext.require();
        if (!limits.includes(shopId, PlanLimits.ACCOUNTING)) {
            throw ExportRejectedException.featureUnavailable();
        }
        Country country = countries.of(shopId);
        var zone = country.timeZone();
        ExportPeriod period = ExportPeriod.of(from, to, LocalDate.now(clock.withZone(zone)));
        List<Line> lines = lines(shopId, period.start(zone), period.end(zone), ExportSheet.MAX_ROWS + 1);
        if (lines.size() > ExportSheet.MAX_ROWS) {
            throw ExportRejectedException.tooLarge();
        }
        var sheet = new ExportSheet(language, zone, country.currencyExponent());
        sheet.row(List.of(
                sheet.text("Date", "Date"),
                sheet.text("Facture", "Invoice"),
                sheet.text("Début de période", "Period start"),
                sheet.text("Fin de période", "Period end"),
                sheet.text("Libellé", "Description"),
                sheet.text("Montant", "Amount"),
                sheet.text("Devise", "Currency")));
        lines.forEach(line -> sheet.row(List.of(
                sheet.day(line.issuedAt()),
                line.number(),
                line.periodStart() == null ? "" : sheet.day(line.periodStart()),
                // Comme sur la facture : la fin est le dernier jour couvert.
                line.periodEnd() == null ? "" : sheet.day(line.periodEnd().minus(Duration.ofDays(1))),
                line.label(),
                sheet.amount(line.amount()),
                line.currency())));
        return sheet.attachment(sheet.text("factures", "invoices"), period);
    }

    private List<Line> lines(UUID shopId, Instant start, Instant end, int limit) {
        return jdbc.query(
                """
                select i.issued_at, i.number, i.period_start, i.period_end, l.value ->> 'label' as label,
                       (l.value ->> 'amount')::bigint as amount, i.currency
                from subscriptions.invoices i
                cross join lateral jsonb_array_elements(i.lines) with ordinality as l(value, position)
                where i.shop_id = ? and i.issued_at >= ? and i.issued_at < ?
                order by i.issued_at, i.number, l.position
                limit ?
                """,
                (rs, row) -> new Line(
                        rs.getTimestamp("issued_at").toInstant(),
                        rs.getString("number"),
                        instant(rs.getTimestamp("period_start")),
                        instant(rs.getTimestamp("period_end")),
                        rs.getString("label"),
                        rs.getLong("amount"),
                        rs.getString("currency")),
                shopId,
                Timestamp.from(start),
                Timestamp.from(end),
                limit);
    }

    private static Instant instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private record Line(
            Instant issuedAt,
            String number,
            Instant periodStart,
            Instant periodEnd,
            String label,
            long amount,
            String currency) {}
}
