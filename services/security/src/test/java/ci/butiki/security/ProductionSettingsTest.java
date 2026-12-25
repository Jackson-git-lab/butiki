package ci.butiki.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class ProductionSettingsTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ProductionSettingsAutoConfiguration.class));

    @Test
    void developmentIsNotChecked() {
        runner.withPropertyValues("butiki.production.secrets.[KEY]=court")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void productionListsEveryProblemWithoutQuotingValues() {
        runner.withPropertyValues(
                        "spring.profiles.active=prod",
                        "butiki.production.secrets.[EMPTY]=",
                        "butiki.production.secrets.[SHORT]=abcdef123456",
                        "butiki.production.secrets.[REPEATED]=00000000000000000000000000000000",
                        "butiki.production.passwords.[PASSWORD]=butiki-dev",
                        "butiki.production.aes-keys.[BROKEN]=pas-du-base64!",
                        "butiki.production.optional.[UNSET]=")
                .run(context -> assertThat(context)
                        .getFailure()
                        .hasMessageContaining("EMPTY : manquante")
                        .hasMessageContaining("SHORT : trop courte")
                        .hasMessageContaining("REPEATED : valeur d'exemple")
                        .hasMessageContaining("PASSWORD : valeur d'exemple")
                        .hasMessageContaining("BROKEN : clé nulle")
                        .message()
                        .doesNotContain("abcdef123456", "butiki-dev", "UNSET"));
    }
}
