package ci.butiki.identity.mfa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ci.butiki.identity.mfa.MfaRejectedException.Reason;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

class LockoutsTest {

    private static final MfaProperties PROPERTIES = new MfaProperties(
            "Butiki",
            Duration.ofMinutes(10),
            Duration.ofMinutes(10),
            5,
            Duration.ofMinutes(15),
            Duration.ofHours(24),
            "0 0 4 * * *",
            "x".repeat(20));

    @Test
    void failsClosedWhenValkeyIsDown() {
        var redis = mock(StringRedisTemplate.class);
        when(redis.getExpire(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any()))
                .thenThrow(new RedisConnectionFailureException("down"));
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("down"));
        var lockouts = new Lockouts(redis, PROPERTIES);
        UUID account = UUID.randomUUID();

        assertThatThrownBy(() -> lockouts.requireOpen(account))
                .isInstanceOfSatisfying(
                        MfaRejectedException.class, e -> assertThat(e.reason()).isEqualTo(Reason.UNAVAILABLE));
        assertThatThrownBy(() -> lockouts.recordFailure(account))
                .isInstanceOfSatisfying(
                        MfaRejectedException.class, e -> assertThat(e.reason()).isEqualTo(Reason.UNAVAILABLE));
    }
}
