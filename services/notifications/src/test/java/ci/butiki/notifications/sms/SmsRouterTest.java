package ci.butiki.notifications.sms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.notifications.SendResult;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SmsRouterTest {

    private static SmsSender sender(String provider) {
        return new SmsSender() {
            @Override
            public String provider() {
                return provider;
            }

            @Override
            public SendResult send(SmsMessage message) {
                return SendResult.sent(null);
            }
        };
    }

    private final List<SmsSender> both = List.of(sender("journal"), sender("orange-ci"));

    @Test
    void countryRouteWinsOverTheDefault() {
        var router = new SmsRouter(both, Map.of("CI", "orange-ci"), "journal", "Butiki");

        assertThat(router.route("+2250712345678"))
                .get()
                .extracting(SmsSender::provider)
                .isEqualTo("orange-ci");
    }

    @Test
    void countryWithoutRouteUsesTheDefault() {
        var router = new SmsRouter(both, Map.of("CI", "orange-ci"), "journal", "Butiki");

        assertThat(router.route("+221771234567"))
                .get()
                .extracting(SmsSender::provider)
                .isEqualTo("journal");
    }

    @Test
    void noneMeansNoSms() {
        var router = new SmsRouter(both, Map.of("CI", "orange-ci"), "none", "Butiki");

        assertThat(router.route("+221771234567")).isEmpty();
        assertThat(router.route("illisible")).isEmpty();
    }

    @Test
    void routeToAMissingProviderFailsAtStartup() {
        assertThatThrownBy(
                        () -> new SmsRouter(List.of(sender("journal")), Map.of("CI", "orange-ci"), "journal", "Butiki"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("butiki.sms.routes.CI")
                .hasMessageContaining("orange-ci");
        assertThatThrownBy(() -> new SmsRouter(List.of(sender("journal")), Map.of(), "orange-ci", "Butiki"))
                .hasMessageContaining("butiki.sms.default");
    }

    @Test
    void unknownCountryInRoutesFailsAtStartup() {
        assertThatThrownBy(() -> new SmsRouter(both, Map.of("XX", "journal"), "journal", "Butiki"))
                .hasMessageContaining("XX");
    }

    @Test
    void senderNameMustBeAlphanumericAndShort() {
        assertThatThrownBy(() -> new SmsRouter(both, Map.of(), "journal", "Butiki Shop"))
                .hasMessageContaining("sender-name");
        assertThatThrownBy(() -> new SmsRouter(both, Map.of(), "journal", "ButikiButiki1"))
                .hasMessageContaining("sender-name");
        assertThat(new SmsRouter(both, Map.of(), "journal", "Butiki").senderName())
                .isEqualTo("Butiki");
    }
}
