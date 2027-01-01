package ci.butiki.commerce.shop;

import static ci.butiki.commerce.shop.DomainProblem.RESOLVER_UNAVAILABLE;
import static ci.butiki.commerce.shop.DomainProblem.TARGET_MISSING;
import static ci.butiki.commerce.shop.DomainProblem.TARGET_WRONG;
import static ci.butiki.commerce.shop.DomainProblem.TXT_MISMATCH;
import static ci.butiki.commerce.shop.DomainProblem.TXT_MISSING;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Contrôle DNS avec un faux résolveur. */
class DomainCheckTest {

    private final Map<String, List<String>> records = new HashMap<>();
    private final DnsLookup dns = (name, type) -> records.getOrDefault(type + " " + name, List.of());

    private List<DomainProblem> check(String host, String... addresses) {
        return new DomainCheck(dns, "boutiques.butiki.ci", List.of(addresses)).check(host, "jeton");
    }

    private void record(String type, String name, String... values) {
        records.put(type + " " + name, List.of(values));
    }

    private void proof(String host) {
        record("TXT", "_butiki." + host, "\"butiki-verification=jeton\"");
    }

    @Test
    void acceptsAProvenNameWithACnameToThePlatform() {
        proof("www.chez-awa.com");
        record("CNAME", "www.chez-awa.com", "Boutiques.Butiki.ci.");

        assertThat(check("www.chez-awa.com")).isEmpty();
    }

    @Test
    void followsAChainOfAliases() {
        proof("www.chez-awa.com");
        record("CNAME", "www.chez-awa.com", "chez-awa.com.");
        record("A", "chez-awa.com", "203.0.113.7");

        assertThat(check("www.chez-awa.com", "203.0.113.7")).isEmpty();
    }

    @Test
    void acceptsABareDomainPointingToTheServersOnly() {
        proof("chez-awa.com");
        record("A", "chez-awa.com", "203.0.113.7");
        record("AAAA", "chez-awa.com", "2001:db8:0:0:0:0:0:7");

        assertThat(check("chez-awa.com", "203.0.113.7", "2001:db8::7")).isEmpty();
        assertThat(check("chez-awa.com", "203.0.113.7")).containsExactly(TARGET_WRONG);
    }

    @Test
    void withoutConfiguredAddressesThoseOfTheTargetCount() {
        proof("chez-awa.com");
        record("A", "chez-awa.com", "203.0.113.7");
        record("A", "boutiques.butiki.ci", "203.0.113.7");

        assertThat(check("chez-awa.com")).isEmpty();
    }

    @Test
    void reportsBothRecords() {
        assertThat(check("chez-awa.com")).containsExactly(TXT_MISSING, TARGET_MISSING);
    }

    @Test
    void theProofBelongsToOneShop() {
        record("TXT", "_butiki.chez-awa.com", "butiki-verification=autre-boutique");
        record("CNAME", "chez-awa.com", "boutiques.butiki.ci");

        assertThat(check("chez-awa.com")).containsExactly(TXT_MISMATCH);
    }

    @Test
    void aSilentResolverProvesNothing() {
        DnsLookup down = (name, type) -> {
            throw new DnsLookup.Unavailable("panne", null);
        };

        assertThat(new DomainCheck(down, "boutiques.butiki.ci", List.of()).check("chez-awa.com", "jeton"))
                .containsExactly(RESOLVER_UNAVAILABLE);
    }
}
