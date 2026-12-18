package ci.butiki.commerce.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class InvoicePropertiesTest {

    private static InvoiceProperties with(InvoiceProperties.Seller seller) {
        return new InvoiceProperties(
                URI.create("http://localhost:3900"),
                "garage",
                "butiki-invoices",
                "",
                "",
                Duration.ofMinutes(5),
                Duration.ofMinutes(1),
                seller);
    }

    private static final InvoiceProperties.Seller COMPLETE =
            new InvoiceProperties.Seller("Butiki SARL", "Abidjan", "RCCM", "NCC", "TVA non applicable");
    private static final InvoiceProperties.Seller PLACEHOLDER = new InvoiceProperties.Seller(
            "Butiki SARL", "Abidjan", InvoiceProperties.TO_COMPLETE, "NCC", "TVA non applicable");

    @Test
    void aSellerWithAMarkerOrABlankIsIncomplete() {
        assertThat(COMPLETE.complete()).isTrue();
        assertThat(PLACEHOLDER.complete()).isFalse();
        assertThat(new InvoiceProperties.Seller("A", "B", "C", "D", " ").complete())
                .isFalse();
        assertThat(new InvoiceProperties.Seller("A", "B", "C", "D", "À COMPLÉTER").complete())
                .isFalse();
    }

    @Test
    void productionRefusesTheMarkerButDevelopmentAcceptsIt() {
        var production = new MockEnvironment().withProperty("spring.profiles.active", "prod");
        production.setActiveProfiles("prod");

        assertThatThrownBy(() -> new InvoiceSettingsCheck(with(PLACEHOLDER), production).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("butiki.invoices.seller");
        assertThatCode(() -> new InvoiceSettingsCheck(with(COMPLETE), production).afterPropertiesSet())
                .doesNotThrowAnyException();
        assertThatCode(() -> new InvoiceSettingsCheck(with(PLACEHOLDER), new MockEnvironment()).afterPropertiesSet())
                .doesNotThrowAnyException();
    }
}
