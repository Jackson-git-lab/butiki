package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;

class CertificateControllerTest {

    private final PublicShops shops = mock(PublicShops.class);
    private final CustomDomains domains = mock(CustomDomains.class);
    private final CertificateController controller =
            new CertificateController(shops, domains, new ShopProperties("http://identite", "secret", "butiki.ci"));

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

    @Test
    void acceptsTheProvenDomainOfAPublishedShopWhoseOfferIncludesIt() {
        UUID shopId = UUID.randomUUID();
        when(domains.shopServing("www.chez-awa.com")).thenReturn(Optional.of(shopId));
        when(domains.entitledShop(shopId)).thenReturn(true);
        when(shops.isPublished(shopId)).thenReturn(true);

        assertThat(controller.allow("WWW.Chez-Awa.com").getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void refusesACustomDomainWithoutTheOfferOrWithoutAPublishedShop() {
        UUID shopId = UUID.randomUUID();
        when(domains.shopServing("chez-awa.com")).thenReturn(Optional.of(shopId));
        when(shops.isPublished(shopId)).thenReturn(true);
        assertThat(controller.allow("chez-awa.com").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        when(domains.entitledShop(shopId)).thenReturn(true);
        when(shops.isPublished(shopId)).thenReturn(false);
        assertThat(controller.allow("chez-awa.com").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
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
        verify(shops, never()).isPublished(any(String.class));
    }
}
