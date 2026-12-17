package ci.butiki.payments.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.payments.account.PlatformProperties.Account;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PlatformAccountsTest {

    private static Account complete() {
        return new Account("XOF", "id", "cle", "magasin", "secret", "+2250700000000", 150, 150);
    }

    private static PlatformAccounts accounts(boolean simulator, Account account) {
        return new PlatformAccounts(new PlatformProperties(Map.of("CI", account)), simulator);
    }

    @Test
    void aCompleteAccountGivesItsKeyAndItsWebhookSecret() {
        var accounts = accounts(false, complete());

        var platform = accounts.find("CI").orElseThrow();

        assertThat(platform.currency()).isEqualTo("XOF");
        assertThat(platform.key().storeId()).isEqualTo("magasin");
        assertThat(platform.key().credentials().key()).isEqualTo("cle");
        assertThat(platform.maxCollectionRateBps()).isEqualTo(150);
        assertThat(accounts.webhookSecret("CI")).contains("secret");
    }

    @Test
    void aCountryWithoutSecretsHasNoAccountEvenInProduction() {
        var accounts = accounts(false, new Account("XOF", "", "", "", "", "", 150, 150));

        assertThat(accounts.find("CI")).isEmpty();
        assertThat(accounts.webhookSecret("CI")).isEmpty();
        assertThat(accounts.find("SN")).isEmpty();
        assertThat(accounts.find(null)).isEmpty();
    }

    @Test
    void anIncompleteAccountRefusesToStartInProduction() {
        for (Account incomplete : new Account[] {
            new Account("XOF", "id", "cle", "magasin", "secret", "", 150, 150),
            new Account("XOF", "id", "", "magasin", "secret", "+2250700000000", 150, 150),
            new Account("XOF", "id", "cle", "magasin", "", "+2250700000000", 150, 150),
            new Account("", "id", "cle", "magasin", "secret", "+2250700000000", 150, 150),
            new Account("XOF", "id", "cle", "magasin", "secret", "+2250700000000", 10_000, 150)
        }) {
            assertThatThrownBy(() -> accounts(false, incomplete))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("butiki.payments.platform.CI");
        }
    }

    @Test
    void theFakeJekoOnlyNeedsWhatCollects() {
        var onlyCollecting = new Account("XOF", "id", "cle", "magasin", "secret", "", 150, 150);

        assertThat(accounts(true, onlyCollecting).find("CI")).isPresent();
        assertThatThrownBy(() -> accounts(true, new Account("XOF", "id", "", "magasin", "secret", "", 150, 150)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void theCurrencyMustBeTheOneOfTheCountry() {
        assertThatThrownBy(() -> accounts(
                        true, new Account("EUR", "id", "cle", "magasin", "secret", "+2250700000000", 150, 150)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("XOF");
    }

    @Test
    void secretsNeverAppearInTheTextForm() {
        assertThat(complete().toString()).doesNotContain("cle", "secret", "+2250700000000");
        assertThat(accounts(false, complete()).find("CI").orElseThrow().toString())
                .doesNotContain("cle");
    }
}
