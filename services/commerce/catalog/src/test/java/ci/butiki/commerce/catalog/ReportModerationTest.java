package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.catalog.ReportViews.Decision;
import ci.butiki.commerce.catalog.ReportViews.DecisionRequest;
import ci.butiki.commerce.catalog.ReportViews.ReasonRequest;
import ci.butiki.commerce.tenancy.ShopDirectory;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/** Règles des décisions, sans base : ProductModerationFlowTest (module app) vérifie le reste. */
class ReportModerationTest {

    private final UUID shopId = UUID.randomUUID();
    private final UUID reportId = UUID.randomUUID();
    private final UUID productId = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);
    private final ProductRepository products = mock(ProductRepository.class);
    private final ProductCatalog catalog = mock(ProductCatalog.class);
    private final ShopDirectory directory = mock(ShopDirectory.class);
    private final AdminReportController controller = new AdminReportController(new ReportModeration(
            jdbc,
            transactions,
            products,
            catalog,
            directory,
            Clock.fixed(Instant.parse("2026-12-30T10:00:00Z"), ZoneOffset.UTC)));
    private final Jwt jwt = Jwt.withTokenValue("t")
            .header("alg", "none")
            .subject(actor.toString())
            .build();

    @BeforeEach
    void database() {
        when(transactions.execute(any()))
                .thenAnswer(call -> call.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
        when(jdbc.queryForList(contains("select shop_id"), ArgumentMatchers.<Class<UUID>>any(), any(Object[].class)))
                .thenReturn(List.of(shopId));
        when(directory.nameOf(shopId)).thenReturn(Optional.of("Chez Awa"));
        when(directory.slugOf(shopId)).thenReturn(Optional.of("chez-awa"));
    }

    private void stored(ReportStatus status, UUID product) {
        when(jdbc.query(anyString(), ArgumentMatchers.<RowMapper<Object>>any(), any(Object[].class)))
                .thenAnswer(call -> List.of(call.<RowMapper<?>>getArgument(1).mapRow(row(status, product), 0)));
    }

    private ResultSet row(ReportStatus status, UUID product) throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getObject("id", UUID.class)).thenReturn(reportId);
        when(rs.getObject("shop_id", UUID.class)).thenReturn(shopId);
        when(rs.getObject("product_id", UUID.class)).thenReturn(product);
        when(rs.getString("reason")).thenReturn("FRAUD");
        when(rs.getString("source")).thenReturn("CUSTOMER");
        when(rs.getString("status")).thenReturn(status.name());
        when(rs.getTimestamp("created_at")).thenReturn(Timestamp.from(Instant.parse("2026-12-29T10:00:00Z")));
        if (status != ReportStatus.OPEN) {
            when(rs.getTimestamp("decided_at")).thenReturn(Timestamp.from(Instant.parse("2026-12-30T09:00:00Z")));
        }
        return rs;
    }

    private List<String> statements() {
        return mockingDetails(jdbc).getInvocations().stream()
                .filter(call -> call.getMethod().getName().equals("update"))
                .map(call -> String.valueOf((Object) call.getArgument(0)))
                .toList();
    }

    @Test
    void upholdingRemovesTheProductAndWritesTheDecision() {
        stored(ReportStatus.OPEN, productId);

        var response =
                controller.decideProductReport(reportId, new DecisionRequest(Decision.UPHOLD, "  Contrefaçon "), jwt);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(response.getBody().shopName()).isEqualTo("Chez Awa");
        verify(catalog).remove(productId, "Contrefaçon");
        assertThat(statements()).anyMatch(sql -> sql.contains("product_id = ?"));
        assertThat(statements()).anyMatch(sql -> sql.contains("product_moderation_log"));
    }

    @Test
    void dismissingTouchesNoProduct() {
        stored(ReportStatus.OPEN, productId);

        controller.decideProductReport(reportId, new DecisionRequest(Decision.DISMISS, "Rien à redire"), jwt);

        verify(catalog, never()).remove(any(), anyString());
        assertThat(statements()).hasSize(2);
    }

    @Test
    void aShopReportUpheldRemovesNothing() {
        stored(ReportStatus.OPEN, null);

        controller.decideProductReport(reportId, new DecisionRequest(Decision.UPHOLD, "Boutique suspendue"), jwt);

        verify(catalog, never()).remove(any(), anyString());
    }

    @Test
    void aDecidedReportIsNotDecidedAgain() {
        stored(ReportStatus.DISMISSED, productId);

        assertThatThrownBy(() -> controller.decideProductReport(
                        reportId, new DecisionRequest(Decision.UPHOLD, "Trop tard"), jwt))
                .isInstanceOfSatisfying(
                        ReportRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(ReportRejectedException.Reason.ALREADY_DECIDED));
        assertThat(statements()).isEmpty();
    }

    @Test
    void aReasonAndADecisionAreRequired() {
        assertThatThrownBy(() ->
                        controller.decideProductReport(reportId, new DecisionRequest(Decision.DISMISS, " a "), jwt))
                .isInstanceOf(ReportRejectedException.class);
        assertThatThrownBy(() -> controller.decideProductReport(reportId, new DecisionRequest(null, "Motif"), jwt))
                .isInstanceOf(ReportRejectedException.class);
        assertThatThrownBy(() -> controller.eraseProductReport(reportId, new ReasonRequest(null), jwt))
                .isInstanceOf(ReportRejectedException.class);
    }

    @Test
    void anUnknownReportIsNotFound() {
        when(jdbc.queryForList(contains("select shop_id"), ArgumentMatchers.<Class<UUID>>any(), any(Object[].class)))
                .thenReturn(List.of());

        assertThatThrownBy(() -> controller.eraseProductReport(reportId, new ReasonRequest("Demande"), jwt))
                .isInstanceOfSatisfying(
                        ReportRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(ReportRejectedException.Reason.NOT_FOUND));
    }

    @Test
    void erasingDropsTheCommentAndTheFingerprint() {
        stored(ReportStatus.DISMISSED, productId);

        controller.eraseProductReport(reportId, new ReasonRequest("Demande par e-mail"), jwt);

        assertThat(statements()).anyMatch(sql -> sql.contains("comment = null, ip_fingerprint = null"));
    }

    @Test
    void restoringNeedsARemovedProduct() {
        var id = new ShopScopedId(shopId, productId);
        var request = new ReasonRequest("Erreur de notre part");
        when(products.findById(id)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> controller.restoreProduct(shopId, productId, request, jwt))
                .isInstanceOf(ReportRejectedException.class);

        when(products.findById(id))
                .thenReturn(Optional.of(Product.create(shopId, ProductTest.request("Sac", 100L), ProductTest.XOF)));
        assertThatThrownBy(() -> controller.restoreProduct(shopId, productId, request, jwt))
                .isInstanceOfSatisfying(
                        ReportRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(ReportRejectedException.Reason.NOT_REMOVED));

        when(catalog.restore(productId)).thenReturn(true);
        assertThat(controller.restoreProduct(shopId, productId, request, jwt).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(statements()).anyMatch(sql -> sql.contains("product_moderation_log"));
    }

    @Test
    void theListIsPagedAndNeverCached() {
        stored(ReportStatus.OPEN, productId);
        when(jdbc.queryForObject(contains("count(*)"), ArgumentMatchers.<Class<Long>>any(), any(Object[].class)))
                .thenReturn(1L);

        var response = controller.listProductReports(ReportStatus.OPEN, 500, -3);

        assertThat(response.getBody().limit()).isEqualTo(AdminReportController.MAX_PAGE);
        assertThat(response.getBody().offset()).isZero();
        assertThat(response.getBody().total()).isEqualTo(1);
        assertThat(response.getBody().items()).singleElement().satisfies(item -> {
            assertThat(item.shopSlug()).isEqualTo("chez-awa");
            assertThat(item.decisionReason()).isNull();
        });
    }

    @Test
    void refusalsHaveStableCodes() {
        var errors = new ReportErrors();

        for (var reason : ReportRejectedException.Reason.values()) {
            var problem = errors.rejected(new ReportRejectedException(reason)).getBody();
            assertThat(problem.getProperties()).containsKey("code");
            assertThat(problem.getStatus()).isBetween(400, 409);
        }
    }
}
