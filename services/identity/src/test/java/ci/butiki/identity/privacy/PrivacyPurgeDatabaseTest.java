package ci.butiki.identity.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.identity.TestcontainersConfiguration;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/** La purge de part et d'autre de chaque limite, avec PostgreSQL réel et son déclencheur en ajout seul. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class PrivacyPurgeDatabaseTest {

    private static final Duration HOUR = Duration.ofHours(1);

    @Autowired
    PrivacyPurge purge;

    @Autowired
    JdbcTemplate jdbc;

    private final UUID shopId = UUID.randomUUID();
    private final Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    @BeforeEach
    void clean() {
        jdbc.update("delete from identity.shop_invitations");
    }

    @Test
    void securityEventsAreDeletedAfterOneYearOnly() {
        UUID old = event("now() - interval '1 year 1 hour'");
        UUID recent = event("now() - interval '1 year' + interval '1 hour'");

        purge.purge();

        assertThat(exists(old)).isFalse();
        assertThat(exists(recent)).isTrue();
        assertThatThrownBy(() -> jdbc.update("delete from identity.security_events where id = ?", recent))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ajout seul");
    }

    @Test
    void inviteeNameIsErasedThirtyDaysAfterTheInvitationEnds() {
        Duration limit = Duration.ofDays(30);
        UUID closed = invitation("CANCELLED", now.minus(limit).minus(HOUR), now);
        UUID recentlyClosed = invitation("ACCEPTED", now.minus(limit).plus(HOUR), now);
        UUID expired = invitation("PENDING", now, now.minus(limit).minus(HOUR));
        UUID recentlyExpired = invitation("PENDING", now, now.minus(limit).plus(HOUR));

        purge.purge();
        purge.purge();

        assertThat(row(closed)).containsEntry("display_name", "-").containsEntry("status", "CANCELLED");
        assertThat(row(recentlyClosed)).containsEntry("display_name", "Awa");
        assertThat(row(expired))
                .containsEntry("display_name", "-")
                .containsEntry("status", "EXPIRED")
                .containsEntry("email", null);
        assertThat(row(recentlyExpired)).containsEntry("display_name", "Awa").containsEntry("status", "PENDING");
    }

    private UUID event(String createdAt) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "insert into identity.security_events (id, account_id, type, created_at) values (?, ?, 'STEP_UP', "
                        + createdAt + ")",
                id,
                UUID.randomUUID());
        return id;
    }

    private boolean exists(UUID eventId) {
        return jdbc.queryForObject("select count(*) from identity.security_events where id = ?", Integer.class, eventId)
                == 1;
    }

    private UUID invitation(String status, Instant updatedAt, Instant expiresAt) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                """
                insert into identity.shop_invitations (shop_id, id, token_hash, email, display_name, shop_name,
                    staff_profile, status, invited_by, last_sent_at, expires_at, updated_at)
                values (?, ?, sha256(convert_to(?, 'UTF8')), ?, 'Awa', 'Chez Awa', 'SELLER', ?, ?, ?, ?, ?)
                """,
                shopId,
                id,
                id.toString(),
                status.equals("PENDING") ? id + "@example.com" : null,
                status,
                UUID.randomUUID(),
                Timestamp.from(now),
                Timestamp.from(expiresAt),
                Timestamp.from(updatedAt));
        return id;
    }

    private Map<String, Object> row(UUID id) {
        return jdbc.queryForMap(
                "select display_name, status, email from identity.shop_invitations where shop_id = ? and id = ?",
                shopId,
                id);
    }
}
