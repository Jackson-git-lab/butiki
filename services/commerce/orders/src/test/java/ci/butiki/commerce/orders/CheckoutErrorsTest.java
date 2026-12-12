package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.catalog.StockBusyException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

class CheckoutErrorsTest {

    @Test
    void aBusyStockIsA503WithTheCodeAndARetryAfter() {
        var response = new CheckoutErrors().stockBusy(new StockBusyException());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("1");
        assertThat(response.getBody().getProperties()).containsEntry("code", "order.stock-busy");
    }
}
