package ci.butiki.identity.privacy;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Efface chaque nuit les données personnelles arrivées au terme de leur conservation : lignes anciennes du journal de
 * sécurité, nom des invités dont l'invitation est terminée.
 *
 * <p>Plusieurs instances peuvent lancer la purge en même temps : la refaire est sans effet.
 */
@Component
class PrivacyPurge {

    /** Remplace le nom d'un invité : la colonne est obligatoire. */
    static final String ERASED_NAME = "-";

    /** La seconde condition suit la règle du déclencheur, sur l'horloge de la base. */
    private static final String DELETE_SECURITY_EVENTS = """
            delete from identity.security_events
            where created_at < ? and created_at < now() - interval '1 year'
            """;

    /** Invitation jamais acceptée ni annulée : elle est close, et son contact part avec le nom. */
    private static final String CLOSE_EXPIRED_INVITATIONS = """
            update identity.shop_invitations set status = 'EXPIRED', email = null, phone = null, display_name = ?
            where status = 'PENDING' and expires_at < ?
            """;

    private static final String ERASE_INVITEE_NAMES = """
            update identity.shop_invitations set display_name = ?
            where status <> 'PENDING' and updated_at < ? and display_name <> ?
            """;

    private static final Logger log = LoggerFactory.getLogger(PrivacyPurge.class);

    private final JdbcTemplate jdbc;
    private final PrivacyProperties properties;
    private final Clock clock;

    PrivacyPurge(JdbcTemplate jdbc, PrivacyProperties properties, Clock clock) {
        this.jdbc = jdbc;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(cron = "${butiki.privacy.purge-cron}")
    @Transactional
    public void purge() {
        Instant now = clock.instant();
        Instant events = now.atZone(ZoneOffset.UTC)
                .minus(properties.securityEventRetention())
                .toInstant();
        Timestamp invitations = Timestamp.from(now.minus(properties.invitationNameRetention()));
        int deleted = jdbc.update(DELETE_SECURITY_EVENTS, Timestamp.from(events));
        int names = jdbc.update(CLOSE_EXPIRED_INVITATIONS, ERASED_NAME, invitations)
                + jdbc.update(ERASE_INVITEE_NAMES, ERASED_NAME, invitations, ERASED_NAME);
        log.info("Purge : {} lignes du journal de sécurité supprimées, {} noms d'invités effacés", deleted, names);
    }
}
