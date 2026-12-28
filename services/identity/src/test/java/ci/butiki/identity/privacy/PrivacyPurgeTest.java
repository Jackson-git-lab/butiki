package ci.butiki.identity.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.Period;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** Dates limites calculées par la purge, et durées refusées au démarrage. */
class PrivacyPurgeTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);

    @Test
    void cutoffsFollowTheConfiguredDurations() {
        // Le 29 février : un an plus tôt tombe le 28.
        var clock = Clock.fixed(Instant.parse("2028-02-29T12:00:00Z"), ZoneOffset.UTC);
        var properties = new PrivacyProperties(Period.ofYears(1), Duration.ofDays(30));

        new PrivacyPurge(jdbc, properties, clock).purge();

        verify(jdbc).update(contains("security_events"), eq(Timestamp.from(Instant.parse("2027-02-28T12:00:00Z"))));
        verify(jdbc)
                .update(
                        contains("status = 'EXPIRED'"),
                        eq("-"),
                        eq(Timestamp.from(Instant.parse("2028-01-30T12:00:00Z"))));
    }

    @Test
    void securityEventsCannotBeKeptLessThanAYear() {
        assertThatThrownBy(() -> new PrivacyProperties(Period.ofMonths(11), Duration.ofDays(30)))
                .hasMessageContaining("security-event-retention");
        assertThatThrownBy(() -> new PrivacyProperties(Period.ofDays(364), Duration.ofDays(30)))
                .hasMessageContaining("security-event-retention");
        assertThat(new PrivacyProperties(Period.ofMonths(12), Duration.ofDays(30)).securityEventRetention())
                .isEqualTo(Period.ofMonths(12));
    }

    @Test
    void invitationNameRetentionMustBePositive() {
        assertThatThrownBy(() -> new PrivacyProperties(Period.ofYears(1), Duration.ZERO))
                .hasMessageContaining("invitation-name-retention");
    }
}
