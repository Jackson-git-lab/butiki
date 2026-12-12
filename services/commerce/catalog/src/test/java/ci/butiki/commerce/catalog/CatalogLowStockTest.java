package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

class CatalogLowStockTest {

    private final ProductRepository products = mock(ProductRepository.class);
    private final CatalogLowStock alerts = new CatalogLowStock(products, new CatalogProperties(200, 5));

    @Test
    void countsEverythingButDetailsOnlyTheFirstProducts() {
        var item = new LowStockAlerts.Item(UUID.randomUUID(), "Pagne wax", 1, 5);
        when(products.countLowStock(5)).thenReturn(12L);
        when(products.findLowStock(5, PageRequest.of(0, 3))).thenReturn(List.of(item));

        var lowStock = alerts.lowStock(3);

        assertThat(lowStock.total()).isEqualTo(12);
        assertThat(lowStock.items()).containsExactly(item);
    }

    @Test
    void readsNoProductWhenNothingIsLow() {
        when(products.countLowStock(5)).thenReturn(0L);

        var lowStock = alerts.lowStock(3);

        assertThat(lowStock.total()).isZero();
        assertThat(lowStock.items()).isEmpty();
        verify(products, never()).findLowStock(org.mockito.ArgumentMatchers.anyInt(), any());
    }

    @Test
    void aNullLimitOnlyCounts() {
        when(products.countLowStock(5)).thenReturn(4L);

        assertThat(alerts.lowStock(0).items()).isEmpty();
        verify(products, never()).findLowStock(org.mockito.ArgumentMatchers.anyInt(), any());
    }
}
