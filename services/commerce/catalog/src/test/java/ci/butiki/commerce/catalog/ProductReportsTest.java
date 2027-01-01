package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.tenancy.ShopDirectory;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

class ProductReportsTest {

    private final UUID shopId = UUID.randomUUID();
    private final ShopDirectory directory = mock(ShopDirectory.class);
    private final ProductRepository products = mock(ProductRepository.class);
    private final ReportLimiter limiter = mock(ReportLimiter.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);
    private final PublicReportController controller = new PublicReportController(
            new ProductReports(directory, products, limiter, value -> "empreinte de " + value, jdbc, transactions));

    @BeforeEach
    void shopOnline() {
        when(directory.publishedShopId("chez-awa")).thenReturn(Optional.of(shopId));
        when(limiter.allows("empreinte de report:203.0.113.7")).thenReturn(true);
        when(transactions.execute(any()))
                .thenAnswer(call -> call.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
    }

    private HttpStatus send(String slug, UUID productId, ReportReason reason, String comment) {
        var request = new MockHttpServletRequest();
        request.addHeader("X-Client-Ip", "203.0.113.7");
        var response =
                controller.reportToShop(slug, new PublicReportController.Body(productId, reason, comment), request);
        return HttpStatus.valueOf(response.getStatusCode().value());
    }

    /** Les arguments de la seule écriture faite, ou aucun. */
    private Object[] written() {
        return mockingDetails(jdbc).getInvocations().stream()
                .findFirst()
                .map(call -> call.getArguments())
                .orElse(new Object[0]);
    }

    @Test
    void aReportKeepsTheFingerprintNeverTheAddress() {
        assertThat(send("chez-awa", null, ReportReason.FRAUD, "  Faux prix ")).isEqualTo(HttpStatus.ACCEPTED);

        assertThat(written())
                .contains(shopId, "FRAUD", "Faux prix", "empreinte de report:203.0.113.7")
                .doesNotContain("203.0.113.7");
    }

    @Test
    void theAnswerIsTheSameWhenNothingIsKept() {
        UUID unknownProduct = UUID.randomUUID();
        when(products.findById(new ShopScopedId(shopId, unknownProduct))).thenReturn(Optional.empty());

        assertThat(send("inconnue", null, ReportReason.OTHER, null)).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(send("chez-awa", unknownProduct, ReportReason.OTHER, " ")).isEqualTo(HttpStatus.ACCEPTED);
        verifyNoInteractions(jdbc);
    }

    @Test
    void anAddressOverItsLimitIsIgnoredSilently() {
        when(limiter.allows(anyString())).thenReturn(false);

        assertThat(send("chez-awa", null, ReportReason.OTHER, null)).isEqualTo(HttpStatus.ACCEPTED);
        verifyNoInteractions(jdbc, directory);
    }

    @Test
    void aProductOnSaleCanBeReported() {
        Product product = Product.create(
                shopId,
                new ProductRequest(
                        "Sac", null, 100L, null, null, ProductStatus.ACTIVE, null, null, null, null, null, null, null),
                ProductTest.XOF);
        when(products.findById(new ShopScopedId(shopId, product.getId()))).thenReturn(Optional.of(product));

        send("chez-awa", product.getId(), ReportReason.COUNTERFEIT, null);

        verify(products).findById(new ShopScopedId(shopId, product.getId()));
        assertThat(written()).contains(product.getId().toString(), "COUNTERFEIT");
    }

    @Test
    void aReasonIsRequiredAndTheCommentIsShort() {
        assertThatThrownBy(() -> send("chez-awa", null, null, null)).isInstanceOf(ReportRejectedException.class);
        assertThatThrownBy(() -> send("chez-awa", null, ReportReason.OTHER, "x".repeat(301)))
                .isInstanceOf(ReportRejectedException.class);
    }
}
