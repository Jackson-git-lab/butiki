package ci.butiki.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.net.InetAddress;
import java.util.List;
import org.junit.jupiter.api.Test;

class IpRangesTest {

    private static InetAddress ip(String address) throws Exception {
        return InetAddress.getByName(address);
    }

    @Test
    void singleAddressMatchesOnlyItself() throws Exception {
        var ranges = new IpRanges(List.of("203.0.113.7"));
        assertThat(ranges.contains(ip("203.0.113.7"))).isTrue();
        assertThat(ranges.contains(ip("203.0.113.8"))).isFalse();
    }

    @Test
    void cidrRangesIncludingUnalignedOnes() throws Exception {
        var ranges = new IpRanges(List.of("10.0.0.0/8", "192.168.4.0/22"));
        assertThat(ranges.contains(ip("10.200.1.1"))).isTrue();
        assertThat(ranges.contains(ip("11.0.0.1"))).isFalse();
        assertThat(ranges.contains(ip("192.168.7.255"))).isTrue();
        assertThat(ranges.contains(ip("192.168.8.0"))).isFalse();
    }

    @Test
    void ipv6AndFamiliesNeverMix() throws Exception {
        var ranges = new IpRanges(List.of("2001:db8::/32"));
        assertThat(ranges.contains(ip("2001:db8:1::5"))).isTrue();
        assertThat(ranges.contains(ip("2001:db9::1"))).isFalse();
        assertThat(ranges.contains(ip("32.1.13.184"))).isFalse();
    }

    @Test
    void emptyListIsEmpty() {
        assertThat(new IpRanges(List.of()).isEmpty()).isTrue();
    }

    @Test
    void zeroLengthPrefixMatchesEverything() throws Exception {
        assertThat(new IpRanges(List.of("0.0.0.0/0")).contains(ip("198.51.100.1")))
                .isTrue();
    }

    @Test
    void invalidEntriesAreRefusedAtStartup() {
        for (String bad : List.of("pas-une-ip", "10.0.0.0/33", "10.0.0.0/x", "example.com", "10.0.0.0/-1")) {
            assertThatIllegalArgumentException().as(bad).isThrownBy(() -> new IpRanges(List.of(bad)));
        }
    }
}
