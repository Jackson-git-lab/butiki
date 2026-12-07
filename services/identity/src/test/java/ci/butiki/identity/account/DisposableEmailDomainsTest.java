package ci.butiki.identity.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DisposableEmailDomainsTest {

    private static final DisposableEmailDomains DOMAINS = new DisposableEmailDomains();

    @Test
    void loadsTheListWithoutComments() {
        assertThat(DOMAINS.size()).isGreaterThan(1_000);
        assertThat(DOMAINS.isDisposable("x@#")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"awa@yopmail.com", "awa@mailinator.com", "awa@jetable.org", "awa@abc.yopmail.com"})
    void refusesDisposableDomainsAndTheirSubdomains(String email) {
        assertThat(DOMAINS.isDisposable(email)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"awa@gmail.com", "awa@yahoo.fr", "awa@orange.ci", "awa@outlook.com", "awa@butiki.ci"})
    void acceptsUsualProviders(String email) {
        assertThat(DOMAINS.isDisposable(email)).isFalse();
    }
}
