package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;

class CertificateControllerTest {

    private final PublicShops shops = mock(PublicShops.class);
    private final CertificateController controller =
            new CertificateController(shops, new ShopProperties("http://identite", "secret", "butiki.ci"));

    @Test
    void acceptsAPublishedShop() {
        when(shops.isPublished("chez-awa")).thenReturn(true);

        assertThat(controller.allow("chez-awa.butiki.ci").getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(controller.allow("Chez-Awa.Butiki.CI").getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void refusesAnUnknownOrUnpublishedShop() {
        assertThat(controller.allow("inconnue.butiki.ci").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "butiki.ci",
                "chez-awa",
                "chez-awa.exemple.com",
                "chez-awabutiki.ci",
                "chez-awa.butiki.ci.",
                "chez-awa.butiki.ci.exemple.com",
                "a.chez-awa.butiki.ci",
                ".butiki.ci",
                "ab.butiki.ci",
                "-awa.butiki.ci",
                "chez--awa.butiki.ci",
                "chez_awa.butiki.ci",
                "*.butiki.ci"
            })
    void refusesAnInvalidNameWithoutReadingTheShops(String domain) {
        assertThat(controller.allow(domain).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(shops, never()).isPublished(any());
    }
}
