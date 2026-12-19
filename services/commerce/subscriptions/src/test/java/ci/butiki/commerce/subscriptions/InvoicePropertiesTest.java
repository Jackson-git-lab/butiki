package ci.butiki.commerce.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;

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
            new InvoiceProperties.Seller("Butiki SARL", "Abidjan", "RCCM", "NCC", "TVA non applicable", false);
    private static final InvoiceProperties.Seller PLACEHOLDER = new InvoiceProperties.Seller(
            "Butiki SARL", "Abidjan", InvoiceProperties.TO_COMPLETE, "NCC", "TVA non applicable", false);

    @Test
    void aSellerWithAMarkerOrABlankIsIncomplete() {
        assertThat(COMPLETE.complete()).isTrue();
        assertThat(PLACEHOLDER.complete()).isFalse();
        assertThat(new InvoiceProperties.Seller("A", "B", "C", "D", " ", false).complete())
                .isFalse();
        assertThat(new InvoiceProperties.Seller("A", "B", "C", "D", "À COMPLÉTER", false).complete())
                .isFalse();
    }

    @Test
    void incompleteDetailsStopTheStartupUnlessPlaceholdersAreAllowed() {
        var allowed = new InvoiceProperties.Seller("A", "B", InvoiceProperties.TO_COMPLETE, "D", "E", true);

        assertThatThrownBy(() -> new InvoiceSettingsCheck(with(PLACEHOLDER)).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("butiki.invoices.seller");
        assertThatCode(() -> new InvoiceSettingsCheck(with(COMPLETE)).afterPropertiesSet())
                .doesNotThrowAnyException();
        assertThatCode(() -> new InvoiceSettingsCheck(with(allowed)).afterPropertiesSet())
                .doesNotThrowAnyException();
    }
}
