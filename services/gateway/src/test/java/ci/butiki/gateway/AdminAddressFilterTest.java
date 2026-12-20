package ci.butiki.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.support.ipresolver.RemoteAddressResolver;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

class AdminAddressFilterTest {

    private static AdminAddressFilter filter(List<String> allowed, String clientIp) {
        RemoteAddressResolver resolver = new RemoteAddressResolver() {
            @Override
            public InetSocketAddress resolve(ServerWebExchange exchange) {
                return new InetSocketAddress(clientIp, 1234);
            }
        };
        return new AdminAddressFilter(resolver, new AdminProperties(allowed));
    }

    private static MockServerWebExchange call(AdminAddressFilter filter, String path) {
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get(path));
        filter.filter(exchange, e -> Mono.empty()).block();
        return exchange;
    }

    @Test
    void emptyListRefusesEveryoneOnAdminPaths() {
        var filter = filter(List.of(), "10.0.0.5");
        assertThat(call(filter, "/admin/accounts").getResponse().getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(call(filter, "/api/admin/accounts").getResponse().getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void emptyListLeavesOtherPathsAlone() {
        assertThat(call(filter(List.of(), "10.0.0.5"), "/shops/1").getResponse().getStatusCode())
                .isNull();
    }

    @Test
    void listedAddressPassesAndOthersDoNot() {
        assertThat(call(filter(List.of("10.0.0.0/8"), "10.1.2.3"), "/admin/x")
                        .getResponse()
                        .getStatusCode())
                .isNull();
        assertThat(call(filter(List.of("10.0.0.0/8"), "11.1.2.3"), "/admin/x")
                        .getResponse()
                        .getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }
}
