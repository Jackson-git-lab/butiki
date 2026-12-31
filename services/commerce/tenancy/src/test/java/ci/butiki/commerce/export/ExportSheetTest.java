package ci.butiki.commerce.export;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExportSheetTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 31);

    @Test
    void writesAmountsInCurrencyUnitsForTheLanguage() {
        var zone = ZoneId.of("Africa/Banjul");

        assertThat(new ExportSheet("fr", zone, 2).amount(12345)).isEqualTo("123,45");
        assertThat(new ExportSheet("en", zone, 2).amount(5)).isEqualTo("0.05");
        assertThat(new ExportSheet("fr", zone, 0).amount(15000)).isEqualTo("15000");
    }

    @Test
    void usesTheShopTimeAndTheSpreadsheetSeparator() {
        var sheet = new ExportSheet("en", ZoneId.of("Africa/Kampala"), 0);

        assertThat(sheet.dayTime(Instant.parse("2026-12-31T22:30:00Z"))).isEqualTo("2027-01-01 01:30");
        assertThat(new String(sheet.row(List.of("a", "b")).bytes(), StandardCharsets.UTF_8))
                .endsWith("a,b\r\n");
        assertThat(new String(
                        new ExportSheet("fr", ZoneId.of("Africa/Kampala"), 0)
                                .row(List.of("a", "b"))
                                .bytes(),
                        StandardCharsets.UTF_8))
                .endsWith("a;b\r\n");
    }

    @Test
    void boundsThePeriod() {
        assertThat(ExportPeriod.of(TODAY.minusDays(365), TODAY, TODAY).from()).isEqualTo(TODAY.minusDays(365));
        for (var period : new LocalDate[][] {
            {TODAY.minusDays(366), TODAY}, {TODAY, TODAY.minusDays(1)}, {TODAY, TODAY.plusDays(1)}
        }) {
            assertThatThrownBy(() -> ExportPeriod.of(period[0], period[1], TODAY))
                    .isInstanceOf(ExportRejectedException.class);
        }
    }
}
