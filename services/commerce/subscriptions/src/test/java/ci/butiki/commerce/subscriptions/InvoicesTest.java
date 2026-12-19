package ci.butiki.commerce.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.subscriptions.SubscriptionRejectedException.Reason;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopDirectory;
import ci.butiki.commerce.tenancy.ShopProfile;
import java.net.URI;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

class InvoicesTest {

    private static final Instant NOW = Instant.parse("2026-12-17T08:00:00Z");
    private static final InvoiceProperties.Seller SELLER = new InvoiceProperties.Seller(
            "Butiki SARL", "Abidjan, Plateau", "CI-ABJ-2026-B-00000", "0000000A", "TVA non applicable", false);

    /** Le compteur rend 142 ; aucune facture n'existe encore pour l'échéance. */
    private static class CounterJdbc extends FakeJdbc {
        boolean alreadyInvoiced;

        @Override
        @SuppressWarnings("unchecked")
        public <T> T queryForObject(String statement, Class<T> type, Object... args) {
            super.queryForObject(statement, type, args);
            return (T) (type == Boolean.class ? (Object) alreadyInvoiced : (Object) 142L);
        }
    }

    private final CounterJdbc jdbc = new CounterJdbc();
    private final InvoiceStorage storage = mock(InvoiceStorage.class);
    private final SubscriptionOutbox outbox = mock(SubscriptionOutbox.class);
    private final ShopDirectory directory = mock(ShopDirectory.class);
    private final InvoiceProperties properties = new InvoiceProperties(
            URI.create("http://localhost:3900"),
            "garage",
            "butiki-invoices",
            "",
            "",
            Duration.ofMinutes(5),
            Duration.ofMinutes(1),
            SELLER);
    private final UUID shop = UUID.randomUUID();
    private final UUID charge = UUID.randomUUID();
    private final UUID payment = UUID.randomUUID();
    private final Invoices invoices = new Invoices(
            jdbc,
            storage,
            properties,
            outbox,
            directory,
            Clock.fixed(NOW, ZoneOffset.UTC),
            mock(PlatformTransactionManager.class));

    private void issue(long fee) {
        invoices.issue(
                shop,
                Country.CI,
                charge,
                payment,
                false,
                "Essentiel",
                Instant.parse("2026-12-03T09:00:00Z"),
                Instant.parse("2027-01-03T09:00:00Z"),
                5000,
                fee,
                "XOF");
    }

    @Test
    void numbersAreContinuousPerYearWithSixDigits() {
        assertThat(invoices.nextNumber(NOW)).isEqualTo("BTK-2026-000142");
        assertThat(jdbc.sql.getLast()).contains("on conflict (prefix, year)").contains("returning next_value - 1");
        assertThat(jdbc.arguments.getLast()).containsExactly("BTK", 2026);
    }

    @Test
    void theInvoiceHasThePriceAndTheFeesOnSeparateLines() {
        when(directory.profileOf(shop))
                .thenReturn(Optional.of(
                        new ShopProfile("Chez Awa", "chez-awa", Country.CI, "+2250712345678", "awa@example.com")));

        issue(153);

        int insert = jdbc.sql.indexOf(jdbc.sql.stream()
                .filter(q -> q.contains("insert into subscriptions.invoices"))
                .findFirst()
                .orElseThrow());
        List<Object> args = jdbc.arguments.get(insert);
        assertThat(args.get(2)).isEqualTo("BTK-2026-000142");
        assertThat(args.get(3)).isEqualTo(charge);
        assertThat(args.get(4)).isEqualTo(payment);
        assertThat(args.get(5)).isEqualTo(false);
        assertThat(args.get(10).toString()).contains("Chez Awa").contains("+2250712345678");
        assertThat(args.get(11).toString())
                .contains("Abonnement Essentiel, 3 déc. – 2 janv.")
                .contains("5000")
                .contains("Frais du prestataire de paiement")
                .contains("153");
        assertThat(args.get(12)).isEqualTo(5153L);
        assertThat(jdbc.sql).anyMatch(q -> q.contains("insert into subscriptions.invoice_pdf_backlog"));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> data = ArgumentCaptor.forClass(Map.class);
        verify(outbox).publish(eq(shop), eq("commerce.subscription.invoice-issued"), data.capture(), eq(NOW));
        assertThat(data.getValue())
                .containsEntry("number", "BTK-2026-000142")
                .containsEntry("totalAmount", 5153L)
                .containsEntry("shopName", "Chez Awa")
                .containsEntry("country", "CI")
                .containsEntry("currency", "XOF")
                .containsKeys("invoiceId", "periodStart", "periodEnd", "merchant");
    }

    @Test
    void withoutFeesThereIsASingleLineAndWithoutPhoneNoMerchantBlock() {
        issue(0);

        String lines = jdbc.arguments.stream()
                .filter(a -> a.size() > 11 && a.get(2) instanceof String s && s.startsWith("BTK-"))
                .findFirst()
                .orElseThrow()
                .get(11)
                .toString();
        assertThat(lines).doesNotContain("Frais");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> data = ArgumentCaptor.forClass(Map.class);
        verify(outbox).publish(eq(shop), anyString(), data.capture(), any());
        assertThat(data.getValue()).doesNotContainKey("merchant").containsEntry("shopName", "Boutique");
    }

    @Test
    void aChargeAlreadyInvoicedIsNotInvoicedTwice() {
        jdbc.alreadyInvoiced = true;

        assertThat(invoices.issue(
                        shop,
                        Country.CI,
                        charge,
                        payment,
                        false,
                        "Essentiel",
                        NOW,
                        NOW.plusSeconds(60),
                        5000,
                        0,
                        "XOF"))
                .isEmpty();

        verifyNoInteractions(outbox);
        assertThat(jdbc.sql).noneMatch(q -> q.contains("insert into"));
    }

    @Test
    void aPrepaidPeriodGetsItsOwnInvoiceWithoutPeriod() {
        invoices.issue(shop, Country.CI, charge, payment, true, "Essentiel", null, null, 5000, 153, "XOF");

        var args = jdbc.arguments.stream()
                .filter(a -> a.size() > 11 && a.get(2) instanceof String s && s.startsWith("BTK-"))
                .findFirst()
                .orElseThrow();
        assertThat(args.get(5)).isEqualTo(true);
        assertThat(args.get(7)).isNull();
        assertThat(args.get(8)).isNull();
        assertThat(args.get(11).toString()).contains("une période payée d'avance");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> data = ArgumentCaptor.forClass(Map.class);
        verify(outbox).publish(eq(shop), anyString(), data.capture(), any());
        assertThat(data.getValue()).doesNotContainKeys("periodStart", "periodEnd");
    }

    @Test
    void nothingIsInvoicedForAZeroAmount() {
        assertThat(invoices.issue(
                        shop, Country.CI, charge, null, false, "Essentiel", NOW, NOW.plusSeconds(60), 0, 0, "XOF"))
                .isEmpty();

        verifyNoInteractions(outbox);
        assertThat(jdbc.sql).noneMatch(q -> q.contains("insert into"));
    }

    @Test
    void anEmailAloneStillReachesTheMerchantBlock() {
        when(directory.profileOf(shop))
                .thenReturn(Optional.of(new ShopProfile("Chez Awa", "chez-awa", Country.CI, null, "awa@example.com")));

        issue(0);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> data = ArgumentCaptor.forClass(Map.class);
        verify(outbox).publish(eq(shop), anyString(), data.capture(), any());
        assertThat(data.getValue().get("merchant")).isEqualTo(Map.of("email", "awa@example.com"));
    }

    private Map<String, Object> pendingRow() {
        Map<String, Object> row = new HashMap<>();
        row.put("number", "BTK-2026-000142");
        row.put("issued_at", Timestamp.from(NOW));
        row.put("period_start", Timestamp.from(NOW));
        row.put("period_end", Timestamp.from(NOW.plus(Duration.ofDays(30))));
        row.put("currency", "XOF");
        row.put("total_amount", 5153L);
        row.put(
                "seller",
                "{\"legalName\":\"Butiki SARL\",\"address\":\"Abidjan\",\"rccm\":\"R\",\"ncc\":\"N\",\"vatNote\":\"TVA\"}");
        row.put("buyer", "{\"name\":\"Chez Awa\",\"country\":\"CI\",\"phone\":null,\"email\":null}");
        row.put("lines", "[{\"label\":\"Abonnement Essentiel\",\"amount\":5000},{\"label\":\"Frais\",\"amount\":153}]");
        return row;
    }

    @Test
    void thePdfIsWrittenOnceThenItsKeyAndHashAreRecorded() {
        jdbc.rows = List.of(pendingRow());

        assertThat(invoices.storePdf(shop, UUID.randomUUID())).isTrue();

        ArgumentCaptor<byte[]> pdf = ArgumentCaptor.forClass(byte[].class);
        verify(storage).write(eq("invoices/2026/BTK-2026-000142.pdf"), pdf.capture());
        int update = jdbc.sql.indexOf(jdbc.sql.stream()
                .filter(q -> q.startsWith("update subscriptions.invoices set pdf_key"))
                .findFirst()
                .orElseThrow());
        assertThat(jdbc.sql.get(update)).contains("pdf_key is null");
        assertThat(jdbc.arguments.get(update).get(0)).isEqualTo("invoices/2026/BTK-2026-000142.pdf");
        assertThat(jdbc.arguments.get(update).get(1)).isEqualTo(Invoices.sha256(pdf.getValue()));
        assertThat(jdbc.arguments.get(update).get(2)).isEqualTo((long) pdf.getValue().length);
        assertThat(jdbc.sql).anyMatch(q -> q.contains("delete from subscriptions.invoice_pdf_backlog"));
    }

    @Test
    void anInvoiceWithAPdfAlreadyIsLeftAloneAndLeavesTheBacklog() {
        jdbc.rows = List.of();

        assertThat(invoices.storePdf(shop, UUID.randomUUID())).isFalse();

        verifyNoInteractions(storage);
        assertThat(jdbc.sql).anyMatch(q -> q.contains("delete from subscriptions.invoice_pdf_backlog"));
    }

    @Test
    void whenGarageFailsNothingIsRecordedSoTheCatchUpRetries() {
        jdbc.rows = List.of(pendingRow());
        doThrow(new IllegalStateException("Garage indisponible")).when(storage).write(anyString(), any());

        assertThatThrownBy(() -> invoices.storePdf(shop, UUID.randomUUID())).isInstanceOf(IllegalStateException.class);

        assertThat(jdbc.sql).noneMatch(q -> q.startsWith("update subscriptions.invoices set pdf_key"));
        assertThat(jdbc.sql).noneMatch(q -> q.contains("delete from subscriptions.invoice_pdf_backlog"));
    }

    @Test
    void theDownloadUrlIsSignedForFiveMinutesAndOnlyOnceThePdfExists() {
        UUID id = UUID.randomUUID();
        URI signed = URI.create("http://localhost:3900/butiki-invoices/x?signature=1");
        when(storage.presignDownload("invoices/2026/BTK-2026-000142.pdf", "BTK-2026-000142.pdf", Duration.ofMinutes(5)))
                .thenReturn(signed);
        Map<String, Object> row = new HashMap<>();
        row.put("number", "BTK-2026-000142");
        row.put("pdf_key", "invoices/2026/BTK-2026-000142.pdf");
        jdbc.rows = List.of(row);

        assertThat(invoices.downloadUrl(shop, id)).isEqualTo(signed);

        row.remove("pdf_key");
        assertThatThrownBy(() -> invoices.downloadUrl(shop, id))
                .isInstanceOfSatisfying(
                        SubscriptionRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.INVOICE_PENDING));
        jdbc.rows = List.of();
        assertThatThrownBy(() -> invoices.downloadUrl(shop, id))
                .isInstanceOfSatisfying(
                        SubscriptionRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.INVOICE_NOT_FOUND));
    }
}
