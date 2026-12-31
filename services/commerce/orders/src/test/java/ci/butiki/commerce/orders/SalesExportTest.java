package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.export.ExportRejectedException;
import ci.butiki.commerce.export.ExportSheet;
import ci.butiki.commerce.orders.SalesExportQueries.Operation;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.PlanLimits;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopCountries;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SalesExportTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 1);

    private final UUID shopId = UUID.randomUUID();
    private final SalesExportQueries queries = mock(SalesExportQueries.class);
    private final PlanLimits limits = mock(PlanLimits.class);
    private final ShopCountries countries = mock(ShopCountries.class);
    private final SalesExport export = new SalesExport(
            queries, limits, countries, Clock.fixed(Instant.parse("2026-12-31T12:00:00Z"), ZoneOffset.UTC));

    private static Operation operation(OrderStatus status, String reason, String promoCode) {
        return new Operation(
                Instant.parse("2026-12-01T10:00:00Z"),
                status,
                reason,
                "C-1",
                PaymentMethod.WAVE,
                1000,
                100,
                500,
                1400,
                25,
                1425,
                promoCode,
                "GMD");
    }

    @Test
    void separatesSalesFromRefundsAndNeverInventsADeclaredAmount() {
        var sheet = new ExportSheet("fr", ZoneOffset.UTC, 2);

        SalesExport.write(
                sheet,
                List.of(
                        operation(OrderStatus.PAID, null, "=1+1"),
                        operation(OrderStatus.REFUNDED, "TRANSFER_FROM_STORE", "NOEL"),
                        operation(OrderStatus.REFUNDED, "DECLARED_BY_MERCHANT", null)));

        assertThat(new String(sheet.bytes(), StandardCharsets.UTF_8).split("\r\n"))
                .satisfies(lines -> {
                    assertThat(lines[1])
                            .isEqualTo("2026-12-01 10:00;Vente;C-1;Wave;10,00;1,00;5,00;14,00;0,25;14,25;'=1+1;;;GMD");
                    assertThat(lines[2])
                            .isEqualTo("2026-12-01 10:00;Remboursement;C-1;Wave;;;;;;;;14,00;"
                                    + "Transfert demandé depuis le magasin;GMD");
                    assertThat(lines[3])
                            .isEqualTo("2026-12-01 10:00;Remboursement;C-1;Wave;;;;;;;;;Déclaré par le commerçant;GMD");
                });
    }

    @Test
    void isPartOfThePlan() {
        ShopContext.run(shopId, () -> {
            assertThatThrownBy(() -> export.export(DAY, DAY, "fr")).isInstanceOf(ExportRejectedException.class);
            return null;
        });
    }

    @Test
    void refusesRatherThanTruncates() {
        when(limits.includes(shopId, PlanLimits.ACCOUNTING)).thenReturn(true);
        when(countries.of(shopId)).thenReturn(Country.SN);
        when(queries.operations(any(), any(), any(), anyInt()))
                .thenReturn(Collections.nCopies(ExportSheet.MAX_ROWS + 1, operation(OrderStatus.PAID, null, null)));

        ShopContext.run(shopId, () -> {
            assertThatThrownBy(() -> export.export(DAY, DAY, "fr"))
                    .isInstanceOfSatisfying(
                            ExportRejectedException.class,
                            e -> assertThat(e.getBody().getProperties()).containsEntry("code", "export.too-large"));
            return null;
        });
    }
}
