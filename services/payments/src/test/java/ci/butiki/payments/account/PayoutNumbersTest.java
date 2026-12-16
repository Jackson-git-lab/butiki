package ci.butiki.payments.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ci.butiki.payments.account.AccountRejectedException.Reason;
import ci.butiki.payments.secrets.NumberFingerprint;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PayoutNumbersTest {

    private static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");
    private static final UUID SHOP = UUID.randomUUID();

    private final PayoutNumberStore changes = mock(PayoutNumberStore.class);
    private final MerchantAccountStore accounts = mock(MerchantAccountStore.class);
    private final IdentityOtp identity = mock(IdentityOtp.class);
    private final NumberFingerprint fingerprint = mock(NumberFingerprint.class);
    private final PayoutNumbers numbers = new PayoutNumbers(
            changes,
            accounts,
            null,
            null,
            identity,
            null,
            fingerprint,
            new PayoutNumberProperties(
                    URI.create("http://identite"),
                    "secret",
                    URI.create("https://pro.butiki.ci/n"),
                    Duration.ofHours(24),
                    Duration.ofDays(7),
                    Duration.ofMinutes(10)),
            null,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void readyAccount() {
        var account = new MerchantAccount(SHOP, "CI", 1);
        account.status = AccountStatus.READY;
        account.payoutNumberHash = "ancien";
        when(accounts.find(SHOP)).thenReturn(Optional.of(account));
        when(fingerprint.of(anyString())).thenReturn("nouveau");
    }

    @Test
    void signInOlderThanTenMinutesIsRefused() {
        assertRefused(NOW.minus(Duration.ofMinutes(11)), Reason.LOGIN_TOO_OLD);
        assertRefused(null, Reason.LOGIN_TOO_OLD);
    }

    @Test
    void oneChangeAWeek() {
        when(changes.lastConfirmed(SHOP)).thenReturn(Optional.of(NOW.minus(Duration.ofDays(6))));

        assertRefused(NOW, Reason.CHANGED_RECENTLY);
    }

    @Test
    void cancelLinkNamesItsShop() {
        var token = CancelToken.create(SHOP);

        assertThat(CancelToken.parse(token.value())).hasValue(token);
        assertThat(CancelToken.parse("x".repeat(45))).isEmpty();
        assertThat(CancelToken.parse(null)).isEmpty();
        // L'alerte part par SMS : deux messages au plus avec le texte.
        assertThat("https://pro.butiki.ci/n#" + token.value()).hasSizeLessThanOrEqualTo(70);
    }

    @Test
    void everyQueryIsBoundToAShop() throws Exception {
        for (Field field : PayoutNumberStore.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getName().equals("DUE")) {
                continue;
            }
            String sql = (String) field.get(null);
            assertThat(sql)
                    .as(field.getName())
                    .contains(sql.stripLeading().startsWith("insert") ? "shop_id" : "where shop_id = ?");
        }
    }

    private void assertRefused(Instant authTime, Reason reason) {
        assertThatThrownBy(() -> numbers.request(SHOP, UUID.randomUUID(), authTime, "+2250705060708", "fr", "jeton"))
                .isInstanceOfSatisfying(
                        AccountRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(reason));
        verifyNoInteractions(identity);
    }
}
