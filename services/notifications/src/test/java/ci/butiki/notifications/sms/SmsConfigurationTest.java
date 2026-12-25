package ci.butiki.notifications.sms;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class SmsConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withBean(Clock.class, Clock::systemUTC)
            .withUserConfiguration(SmsConfiguration.class);

    @Test
    void orangeAdapterIsNotCreatedByDefault() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBeansOfType(SmsSender.class).values())
                    .extracting(SmsSender::provider)
                    .containsExactly("journal");
        });
    }

    @Test
    void routeToTheDisabledOrangeAdapterStopsTheStartup() {
        runner.withPropertyValues("butiki.sms.routes.CI=orange-ci").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .hasRootCauseMessage(
                            "butiki.sms.routes.CI vise le fournisseur « orange-ci », absent ou désactivé (disponibles : [journal])");
        });
    }

    @Test
    void enabledOrangeAdapterNeedsItsKeys() {
        runner.withPropertyValues("butiki.sms.orange-ci.enabled=true").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(IllegalStateException.class);
        });
    }

    @Test
    void enabledOrangeAdapterCanBeRouted() {
        runner.withPropertyValues(
                        "butiki.sms.orange-ci.enabled=true",
                        "butiki.sms.orange-ci.client-id=id",
                        "butiki.sms.orange-ci.client-secret=secret",
                        "butiki.sms.orange-ci.sender-address=+2250000",
                        "butiki.sms.routes.CI=orange-ci")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(SmsRouter.class).route("+2250712345678"))
                            .get()
                            .extracting(SmsSender::provider)
                            .isEqualTo("orange-ci");
                });
    }

    @Test
    void journalRouteStopsTheStartupInProduction() {
        runner.withPropertyValues("spring.profiles.active=prod", "butiki.sms.routes.CI=journal")
                .run(context -> assertThat(context)
                        .getFailure()
                        .hasRootCauseMessage("butiki.sms.routes : « journal » est réservé au développement"));
    }
}
