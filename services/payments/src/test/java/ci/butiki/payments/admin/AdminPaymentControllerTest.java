package ci.butiki.payments.admin;

import static ci.butiki.payments.admin.AdminPaymentController.DEFAULT_PERIOD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ci.butiki.payments.account.AccountStatus;
import ci.butiki.payments.admin.AdminViews.AdminAccountPage;
import ci.butiki.payments.payment.PaymentStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/** Période lue, bornes des pages et filtres refusés, sans base. */
class AdminPaymentControllerTest {

    private static final Instant NOW = Instant.parse("2026-06-15T12:00:00Z");

    private final AdminPayments payments = mock(AdminPayments.class);
    private final AdminPaymentController controller =
            new AdminPaymentController(payments, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void withoutShopOrOrderOnlyTheLastThirtyDaysAreRead() {
        controller.transactions(null, " ", null, null, null, null, 50, 0);

        verify(payments).transactions(null, null, null, null, NOW.minus(DEFAULT_PERIOD), null, 50, 0);
    }

    @Test
    void aShopAnOrderOrAMismatchIsReadWhateverItsDate() {
        UUID shop = UUID.randomUUID();
        controller.transactions(shop, null, null, null, null, null, 50, 0);
        controller.transactions(null, " CA-1 ", null, null, null, null, 50, 0);
        controller.transactions(null, null, PaymentStatus.AMOUNT_MISMATCH, null, null, null, 50, 0);

        verify(payments).transactions(shop, null, null, null, null, null, 50, 0);
        verify(payments).transactions(null, "CA-1", null, null, null, null, 50, 0);
        verify(payments).transactions(null, null, PaymentStatus.AMOUNT_MISMATCH, null, null, null, 50, 0);
    }

    @Test
    void thePageStaysWithinItsBounds() {
        UUID shop = UUID.randomUUID();
        controller.transactions(shop, null, null, null, null, null, 1000, -5);
        controller.payouts(null, null, null, 0, -1);

        verify(payments).transactions(shop, null, null, null, null, null, 100, 0);
        verify(payments).payouts(null, null, null, 1, 0);
    }

    @Test
    void aPeriodTooLongOrReversedIsRefused() {
        Instant tooOld = NOW.minus(AdminPaymentController.MAX_PERIOD).minus(Duration.ofSeconds(1));

        assertThatThrownBy(() -> controller.transactions(null, null, null, null, tooOld, null, 50, 0))
                .isInstanceOf(AdminPaymentErrors.InvalidFilterException.class);
        assertThatThrownBy(() -> controller.transactions(null, null, null, null, NOW, tooOld, 50, 0))
                .isInstanceOf(AdminPaymentErrors.InvalidFilterException.class);
        assertThatThrownBy(() -> controller.platformPayouts("civ", null, 50, 0))
                .isInstanceOf(AdminPaymentErrors.InvalidFilterException.class);
        verifyNoInteractions(payments);
    }

    @Test
    @SuppressWarnings("unchecked")
    void accountsAreListedByStatusWithoutAnyIdentity() throws SQLException {
        UUID shop = UUID.randomUUID();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ResultSet row = mock(ResultSet.class);
        when(row.getObject("shop_id", UUID.class)).thenReturn(shop);
        when(row.getString("country")).thenReturn("CI");
        when(row.getString("status")).thenReturn("KYC_FAILED");
        when(row.getTimestamp("updated_at")).thenReturn(Timestamp.from(NOW));
        when(jdbc.query(contains("a.status = ?"), any(RowMapper.class), eq("KYC_FAILED"), eq(101), eq(0)))
                .thenAnswer(call -> List.of(((RowMapper<?>) call.getArgument(1)).mapRow(row, 0)));
        var admin =
                new AdminPaymentController(new AdminPayments(jdbc, null, Clock.systemUTC(), null), Clock.systemUTC());

        AdminAccountPage page =
                admin.accounts(AccountStatus.KYC_FAILED, 500, -1).getBody();

        assertThat(page.items())
                .containsExactly(new AdminViews.AdminAccount(shop, "CI", AccountStatus.KYC_FAILED, NOW));
        assertThat(page.hasMore()).isFalse();
        assertThat(AdminPayments.ACCOUNTS).doesNotContain("business_name").doesNotContain("payout_number");
    }

    @Test
    void answersAreNeverCached() {
        assertThat(controller.summary().getHeaders().getCacheControl()).isEqualTo("no-store");
    }
}
