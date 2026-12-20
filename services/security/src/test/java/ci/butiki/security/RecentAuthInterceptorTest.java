package ci.butiki.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.method.HandlerMethod;

class RecentAuthInterceptorTest {

    private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");

    private final RecentAuthInterceptor interceptor = new RecentAuthInterceptor(Clock.fixed(NOW, ZoneOffset.UTC));

    @SuppressWarnings("unused")
    static class Sample {
        @RecentAuth
        void sensitive() {}

        @RecentAuth(maxAgeSeconds = 60)
        void strict() {}

        void open() {}
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void signIn(Instant authTime) {
        var builder = Jwt.withTokenValue("t")
                .header("alg", "RS256")
                .subject("a")
                .issuedAt(NOW.minusSeconds(10))
                .expiresAt(NOW.plusSeconds(60));
        if (authTime != null) {
            builder.claim("auth_time", authTime.getEpochSecond());
        }
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(builder.build()));
    }

    private MockHttpServletResponse call(String method) throws Exception {
        var response = new MockHttpServletResponse();
        var handler = new HandlerMethod(new Sample(), Sample.class.getDeclaredMethod(method));
        boolean allowed = interceptor.preHandle(new MockHttpServletRequest(), response, handler);
        assertThat(allowed).isEqualTo(response.getStatus() == 200);
        return response;
    }

    @Test
    void recentLoginPasses() throws Exception {
        signIn(NOW.minusSeconds(300));
        assertThat(call("sensitive").getStatus()).isEqualTo(200);
    }

    @Test
    void staleLoginIsRefusedWithAStableCode() throws Exception {
        signIn(NOW.minusSeconds(601));
        var response = call("sensitive");
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("\"code\":\"auth.reauthentication-required\"");
    }

    @Test
    void maximumAgeIsConfigurable() throws Exception {
        signIn(NOW.minusSeconds(120));
        assertThat(call("strict").getStatus()).isEqualTo(403);
    }

    @Test
    void missingAuthTimeOrMissingTokenIsRefused() throws Exception {
        signIn(null);
        assertThat(call("sensitive").getStatus()).isEqualTo(403);
        SecurityContextHolder.clearContext();
        assertThat(call("sensitive").getStatus()).isEqualTo(403);
    }

    @Test
    void unannotatedMethodsAreUntouched() throws Exception {
        signIn(NOW.minusSeconds(86_400));
        assertThat(call("open").getStatus()).isEqualTo(200);
    }
}
