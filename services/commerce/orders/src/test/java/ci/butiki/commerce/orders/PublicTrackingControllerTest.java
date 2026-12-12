package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.ErrorResponseException;

class PublicTrackingControllerTest {

    private final OrderTracking tracking = mock(OrderTracking.class);
    private final TrackingRateLimiter limiter = mock(TrackingRateLimiter.class);
    private final PublicTrackingController controller = new PublicTrackingController(tracking, limiter);
    private final MockHttpServletRequest request = new MockHttpServletRequest();

    PublicTrackingControllerTest() {
        request.addHeader("X-Client-Ip", "203.0.113.7");
        when(limiter.blocked("203.0.113.7")).thenReturn(Optional.empty());
    }

    @Test
    void aKnownTokenIsAnsweredAndNeverCached() {
        TrackingView view = TrackingView.of(OrderTrackingTest.order(), "Chez Awa", "chez-awa");
        when(tracking.find("jeton")).thenReturn(Optional.of(view));

        var response = controller.track("jeton", request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isSameAs(view);
        assertThat(response.getHeaders().getCacheControl()).contains("no-store");
        verify(limiter, never()).miss("203.0.113.7");
    }

    @Test
    void anUnknownTokenIsA404AndCountsAsAMiss() {
        when(tracking.find("inconnu")).thenReturn(Optional.empty());

        var response = controller.track("inconnu", request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNull();
        verify(limiter).miss("203.0.113.7");
    }

    @Test
    void anAddressOverTheLimitGetsA429WithRetryAfterAndNoLookup() {
        when(limiter.blocked("203.0.113.7")).thenReturn(Optional.of(Duration.ofSeconds(30)));

        assertThatThrownBy(() -> controller.track("jeton", request))
                .isInstanceOfSatisfying(ErrorResponseException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(e.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("30");
                    assertThat(e.getBody().getProperties()).containsEntry("code", "tracking.too-many");
                });
        verify(tracking, never()).find("jeton");
    }

    @Test
    void withoutTheGatewayHeaderTheConnectionAddressIsUsed() {
        var direct = new MockHttpServletRequest();
        direct.setRemoteAddr("198.51.100.4");

        assertThat(PublicTrackingController.clientIp(direct)).isEqualTo("198.51.100.4");
        assertThat(PublicTrackingController.clientIp(request)).isEqualTo("203.0.113.7");
    }
}
