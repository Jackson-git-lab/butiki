package ci.butiki.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Sinks;

class LoadSheddingFilterTest {

    private final LoadSheddingFilter filter =
            new LoadSheddingFilter(new GatewayProperties(0, 1, Duration.ofSeconds(2)));

    private static MockServerWebExchange request(String path) {
        return MockServerWebExchange.from(MockServerHttpRequest.get(path));
    }

    @Test
    void answers503WithRetryAfterWhenFull() {
        Sinks.Empty<Void> slowRequest = Sinks.empty();
        filter.filter(request("/orders/1"), exchange -> slowRequest.asMono()).subscribe();

        var refused = request("/orders/2");
        filter.filter(refused, exchange -> slowRequest.asMono()).block();

        assertThat(refused.getResponse().getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(refused.getResponse().getHeaders().getFirst("Retry-After")).isEqualTo("2");
    }

    @Test
    void acceptsAgainOnceARequestEnds() {
        Sinks.Empty<Void> slowRequest = Sinks.empty();
        filter.filter(request("/orders/1"), exchange -> slowRequest.asMono()).subscribe();
        slowRequest.tryEmitEmpty();

        var next = request("/orders/2");
        filter.filter(next, exchange -> next.getResponse().setComplete()).block();

        assertThat(next.getResponse().getStatusCode()).isNotEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(filter.inFlight()).isZero();
    }

    @Test
    void neverRefusesHealthProbes() {
        Sinks.Empty<Void> slowRequest = Sinks.empty();
        filter.filter(request("/orders/1"), exchange -> slowRequest.asMono()).subscribe();

        var probe = request("/actuator/health");
        filter.filter(probe, exchange -> probe.getResponse().setComplete()).block();

        assertThat(probe.getResponse().getStatusCode()).isNotEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }
}
