package ci.butiki.commerce.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import ci.butiki.commerce.TestcontainersConfiguration;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopContext;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

/** Factures sur PostgreSQL réel : numérotation sans trou sous concurrence, ajout seul, isolation, rattrapage du PDF. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@TestPropertySource(
        properties = {"butiki.subscriptions.scheduler.enabled=false", "butiki.invoices.catch-up.enabled=false"})
class InvoicesDatabaseTest {

    private static final Instant START = Instant.parse("2026-12-03T09:00:00Z");

    @Autowired
    Invoices invoices;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate tx;

    @MockitoBean
    InvoiceStorage storage;

    /** Garage est en panne par défaut : l'écriture lancée après chaque émission échoue, la facture reste à rattraper. */
    @BeforeEach
    void garageIsDown() {
        reset(storage);
        doThrow(new IllegalStateException("Garage indisponible")).when(storage).write(anyString(), any());
    }

    /** Une boutique avec une échéance payée, prête à être facturée. */
    private record Charged(UUID shop, UUID charge) {}

    private Charged chargedShop() {
        UUID shop = Ids.next();
        UUID charge = Ids.next();
        jdbc.update("""
                insert into subscriptions.subscriptions
                    (shop_id, owner_account_id, country, plan_code, status, trial_granted)
                values (?, ?, 'CI', 'ESSENTIEL', 'TRIAL_ENDED', false)
                """, shop, UUID.randomUUID());
        inShop(shop, () -> jdbc.update("""
                insert into subscriptions.charges
                    (shop_id, id, plan_code, period_start, period_end, kind, merchant_amount, fee_amount, gross_amount,
                     currency, status, paid_at)
                values (?, ?, 'ESSENTIEL', now(), now() + interval '30 days', 'FIRST', 5000, 153, 5153, 'XOF', 'PAID', now())
                """, shop, charge));
        return new Charged(shop, charge);
    }

    private <T> T inShop(UUID shop, java.util.function.Supplier<T> work) {
        return ShopContext.run(shop, () -> tx.execute(status -> work.get()));
    }

    private String issue(Charged c) {
        return inShop(
                c.shop(),
                () -> invoices.issue(
                                c.shop(),
                                Country.CI,
                                c.charge(),
                                UUID.randomUUID(),
                                false,
                                "Essentiel",
                                START,
                                START.plusSeconds(86_400L * 30),
                                5000,
                                153,
                                "XOF")
                        .orElseThrow());
    }

    private UUID invoiceId(Charged c) {
        return inShop(
                c.shop(),
                () -> jdbc.queryForObject(
                        "select id from subscriptions.invoices where shop_id = ?", UUID.class, c.shop()));
    }

    @Test
    void parallelIssuesGetConsecutiveNumbersWithoutGapOrDuplicate() throws Exception {
        List<Charged> shops = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            shops.add(chargedShop());
        }
        ExecutorService pool = Executors.newFixedThreadPool(6);
        try {
            List<CompletableFuture<String>> futures = shops.stream()
                    .map(c -> CompletableFuture.supplyAsync(() -> issue(c), pool))
                    .toList();
            List<Integer> values = new ArrayList<>();
            for (var f : futures) {
                values.add(Integer.parseInt(f.get().substring(9)));
            }
            values.sort(Integer::compare);
            assertThat(values).doesNotHaveDuplicates();
            assertThat(values.getLast() - values.getFirst()).isEqualTo(values.size() - 1);
        } finally {
            pool.shutdown();
        }
    }

    @Test
    void anIssueThatRollsBackGivesItsNumberBack() {
        Charged first = chargedShop();
        Charged second = chargedShop();
        String before = issue(first);

        assertThatThrownBy(() -> inShop(second.shop(), () -> {
                    invoices.issue(
                            second.shop(),
                            Country.CI,
                            second.charge(),
                            null,
                            false,
                            "Essentiel",
                            START,
                            START.plusSeconds(60),
                            5000,
                            0,
                            "XOF");
                    throw new IllegalStateException("annulé");
                }))
                .hasMessage("annulé");

        String after = issue(second);
        assertThat(Integer.parseInt(after.substring(9))).isEqualTo(Integer.parseInt(before.substring(9)) + 1);
    }

    @Test
    void anInvoiceIsIssuedOncePerCharge() {
        Charged c = chargedShop();
        issue(c);

        assertThat(inShop(
                        c.shop(),
                        () -> invoices.issue(
                                c.shop(),
                                Country.CI,
                                c.charge(),
                                null,
                                false,
                                "Essentiel",
                                START,
                                START.plusSeconds(60),
                                5000,
                                153,
                                "XOF")))
                .isEmpty();
        assertThat(inShop(
                        c.shop(),
                        () -> jdbc.queryForObject(
                                "select count(*) from subscriptions.invoices where shop_id = ?", Long.class, c.shop())))
                .isEqualTo(1L);
    }

    @Test
    void theTableIsAppendOnlyExceptTheOneTimePdfFields() {
        Charged c = chargedShop();
        issue(c);
        UUID id = invoiceId(c);

        assertRefused(c, "update subscriptions.invoices set total_amount = 1 where id = ?", id);
        assertRefused(c, "update subscriptions.invoices set number = 'BTK-2000-000001' where id = ?", id);
        assertRefused(c, "update subscriptions.invoices set seller = '{}'::jsonb where id = ?", id);
        assertRefused(c, "delete from subscriptions.invoices where id = ?", id);
        assertThatThrownBy(() -> jdbc.execute("truncate subscriptions.invoices cascade"))
                .isInstanceOf(DataAccessException.class);
        assertRefused(
                c,
                "update subscriptions.invoices set pdf_key = 'k', pdf_sha256 = 'pas-une-empreinte', pdf_size = 3 where id = ?",
                id);
        assertRefused(
                c,
                "update subscriptions.invoices set pdf_key = 'k', pdf_sha256 = repeat('a', 64), pdf_size = 0 where id = ?",
                id);
        assertRefused(
                c,
                "update subscriptions.invoices set pdf_key = 'k', pdf_sha256 = repeat('a', 64), pdf_size = 3,"
                        + " total_amount = 1 where id = ?",
                id);
        assertThat(inShop(
                        c.shop(),
                        () -> jdbc.update(
                                "update subscriptions.invoices set pdf_key = 'k', pdf_sha256 = repeat('a', 64),"
                                        + " pdf_size = 3 where id = ?",
                                id)))
                .isEqualTo(1);
        assertRefused(
                c,
                "update subscriptions.invoices set pdf_key = 'autre', pdf_sha256 = repeat('b', 64), pdf_size = 4"
                        + " where id = ?",
                id);
        assertRefused(
                c,
                "update subscriptions.invoices set pdf_key = null, pdf_sha256 = null, pdf_size = null where id = ?",
                id);
    }

    private void assertRefused(Charged c, String sql, UUID id) {
        assertThatThrownBy(() -> inShop(c.shop(), () -> jdbc.update(sql, id))).isInstanceOf(DataAccessException.class);
    }

    @Test
    void anotherShopSeesNothing() {
        Charged mine = chargedShop();
        Charged other = chargedShop();
        issue(mine);

        assertThat(inShop(other.shop(), () -> invoices.list(other.shop()))).isEmpty();
        assertThat(inShop(mine.shop(), () -> invoices.list(mine.shop()))).hasSize(1);
        assertThatThrownBy(() -> inShop(other.shop(), () -> invoices.downloadUrl(other.shop(), invoiceId(mine))))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void aDoublePaymentGetsASecondConsecutiveInvoiceAndAReplayAddsNothing() {
        Charged c = chargedShop();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();

        String paid = issueFor(c, first, false);
        String credit = issueFor(c, second, true);

        assertThat(Integer.parseInt(credit.substring(9))).isEqualTo(Integer.parseInt(paid.substring(9)) + 1);
        assertThat(inShop(c.shop(), () -> invoices.list(c.shop()))).hasSize(2);
        assertThat(inShop(
                        c.shop(),
                        () -> jdbc.queryForObject(
                                "select count(*) from subscriptions.invoices where shop_id = ? and credit and period_start is null",
                                Long.class,
                                c.shop())))
                .isEqualTo(1L);
        assertThat(inShop(
                        c.shop(),
                        () -> invoices.issue(
                                c.shop(),
                                Country.CI,
                                c.charge(),
                                second,
                                true,
                                "Essentiel",
                                null,
                                null,
                                5000,
                                153,
                                "XOF")))
                .as("même paiement rejoué")
                .isEmpty();
        assertThat(inShop(
                        c.shop(),
                        () -> invoices.issue(
                                c.shop(),
                                Country.CI,
                                c.charge(),
                                first,
                                false,
                                "Essentiel",
                                START,
                                START.plusSeconds(60),
                                5000,
                                153,
                                "XOF")))
                .isEmpty();
        assertThat(inShop(
                        c.shop(),
                        () -> invoices.issue(
                                c.shop(),
                                Country.CI,
                                c.charge(),
                                null,
                                false,
                                "Essentiel",
                                START,
                                START.plusSeconds(60),
                                0,
                                0,
                                "XOF")))
                .as("rien à facturer")
                .isEmpty();
    }

    private String issueFor(Charged c, UUID payment, boolean credit) {
        return inShop(
                c.shop(),
                () -> invoices.issue(
                                c.shop(),
                                Country.CI,
                                c.charge(),
                                payment,
                                credit,
                                "Essentiel",
                                credit ? null : START,
                                credit ? null : START.plusSeconds(86_400L * 30),
                                5000,
                                153,
                                "XOF")
                        .orElseThrow());
    }

    @Test
    void theCatchUpClaimsEachInvoiceOnceAndWritesItsPdfOnceGarageIsBack() {
        Charged c = chargedShop();
        issue(c);
        UUID id = invoiceId(c);
        verify(storage, timeout(10_000).atLeastOnce()).write(anyString(), any());
        jdbc.update(
                "update subscriptions.invoice_pdf_backlog set created_at = now() - interval '10 minutes' where invoice_id = ?",
                id);
        reset(storage);
        doNothing().when(storage).write(anyString(), any());

        assertThat(invoices.catchUp(100)).isGreaterThanOrEqualTo(1);

        assertThat(pdfKey(c)).startsWith("invoices/").endsWith(".pdf");
        assertThat(backlog(id)).isZero();
        assertThat(invoices.catchUp(100))
                .as("plus rien à reprendre pour cette facture")
                .isGreaterThanOrEqualTo(0);
    }

    @Test
    void theCatchUpWritesTheMissingPdfOnceGarageIsBack() throws Exception {
        Charged c = chargedShop();
        issue(c);
        UUID id = invoiceId(c);
        // L'essai lancé juste après la validation a échoué lui aussi.
        verify(storage, timeout(10_000).atLeastOnce()).write(anyString(), any());

        assertThat(storeFailed(c, id)).isTrue();
        assertThat(pdfKey(c)).isNull();
        assertThat(backlog(id)).isEqualTo(1L);

        reset(storage);
        doNothing().when(storage).write(anyString(), any());
        assertThat(invoices.storePdf(c.shop(), id)).isTrue();
        assertThat(invoices.storePdf(c.shop(), id)).as("une seule pose").isFalse();

        assertThat(pdfKey(c)).startsWith("invoices/").endsWith(".pdf");
        assertThat(inShop(
                        c.shop(),
                        () -> jdbc.queryForObject(
                                "select char_length(pdf_sha256) from subscriptions.invoices where id = ?",
                                Integer.class,
                                id)))
                .isEqualTo(64);
        assertThat(backlog(id)).isZero();
    }

    private boolean storeFailed(Charged c, UUID id) {
        try {
            invoices.storePdf(c.shop(), id);
            return false;
        } catch (RuntimeException e) {
            return true;
        }
    }

    private String pdfKey(Charged c) {
        return inShop(
                c.shop(),
                () -> jdbc.queryForObject(
                        "select pdf_key from subscriptions.invoices where shop_id = ?", String.class, c.shop()));
    }

    private long backlog(UUID id) {
        return jdbc.queryForObject(
                "select count(*) from subscriptions.invoice_pdf_backlog where invoice_id = ?", Long.class, id);
    }
}
