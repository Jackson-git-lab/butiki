package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DomainNamesTest {

    @Test
    void keepsTheNameInLowercaseAndPunycode() {
        assertThat(DomainNames.normalize(" https://WWW.Chez-Awa.com/ ", "butiki.ci"))
                .contains("www.chez-awa.com");
        assertThat(DomainNames.normalize("chez-awa.co.ke.", "butiki.ci")).contains("chez-awa.co.ke");
        assertThat(DomainNames.normalize("épicerie-awa.sn", "butiki.ci")).contains("xn--picerie-awa-99a.sn");
        assertThat(DomainNames.normalize("monbutiki.ci", "butiki.ci")).contains("monbutiki.ci");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "chez-awa",
                "localhost",
                "boutique.localhost",
                "serveur.internal",
                "192.168.1.10",
                "2001:db8::1",
                "butiki.ci",
                "chez-awa.butiki.ci",
                "boutiques.Butiki.CI",
                "a..com",
                "-awa.com",
                "awa_.com",
                "chez awa.com",
                "chez-awa.com/produits",
                "chez-awa.com:8443",
                "*.chez-awa.com"
            })
    void refusesWhatIsNotAMerchantDomain(String input) {
        assertThat(DomainNames.normalize(input, "butiki.ci")).isEmpty();
    }
}
