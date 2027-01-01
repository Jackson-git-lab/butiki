package ci.butiki.commerce.catalog;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopCountries;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class ProductScreeningTest {

    private final UUID shopId = UUID.randomUUID();
    private final ProductRepository products = mock(ProductRepository.class);
    private final ShopCountries countries = mock(ShopCountries.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ProductScreening screening = new ProductScreening(
            products,
            new ProhibitedProducts(new ProhibitedProducts.Referential(
                    null,
                    List.of(
                            new ProhibitedProducts.Entry("WEAPONS", List.of("pistolet"), List.of()),
                            new ProhibitedProducts.Entry("LOCAL", List.of("khat"), List.of("SN"))))),
            countries,
            jdbc);

    private Product stored(String name, ProductStatus status) {
        var content =
                new ProductRequest(name, null, 100L, null, null, status, null, null, null, null, null, null, null);
        Product product = Product.create(shopId, content, ProductTest.XOF);
        when(products.findById(new ShopScopedId(shopId, product.getId()))).thenReturn(Optional.of(product));
        return product;
    }

    private void verifyReported(Product product, String word) {
        verify(jdbc).update(anyString(), eq(shopId), any(UUID.class), eq(product.getId()), eq(word));
    }

    @Test
    void aProductOnSaleWithAListedWordIsReportedWithoutReadingTheCountry() {
        Product product = stored("Pistolet à eau", ProductStatus.ACTIVE);

        screening.on(new ProductChanged(shopId, product.getId()));

        verifyReported(product, "pistolet");
        verifyNoInteractions(countries);
    }

    @Test
    void aDraftIsLeftAlone() {
        Product product = stored("Pistolet", ProductStatus.DRAFT);

        screening.on(new ProductChanged(shopId, product.getId()));

        verifyNoInteractions(jdbc);
    }

    @Test
    void aWordOfOneCountryOnlyCountsThere() {
        Product product = stored("Khat", ProductStatus.ACTIVE);
        when(countries.of(shopId)).thenReturn(Country.CI, Country.SN);

        screening.on(new ProductChanged(shopId, product.getId()));
        verify(jdbc, never()).update(anyString(), eq(shopId), any(), any(), any());

        screening.on(new ProductChanged(shopId, product.getId()));
        verifyReported(product, "khat");
    }
}
