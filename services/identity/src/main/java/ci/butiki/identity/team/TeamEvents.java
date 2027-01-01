package ci.butiki.identity.team;

import ci.butiki.identity.account.StaffProfile;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Journal de l'équipe, en ajout seul : des identifiants et des profils, jamais de nom ni de contact. */
@Component
class TeamEvents {

    enum Type {
        INVITED,
        RESENT,
        CANCELLED,
        JOINED,
        PROFILE_CHANGED,
        REMOVED,
        LEFT
    }

    private final JdbcTemplate jdbc;

    TeamEvents(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    void invitation(UUID shopId, UUID actorId, UUID invitationId, Type type, StaffProfile profile) {
        add(shopId, actorId, null, invitationId, type, null, profile);
    }

    void member(UUID shopId, UUID actorId, UUID subjectId, Type type, StaffProfile before, StaffProfile after) {
        add(shopId, actorId, subjectId, null, type, before, after);
    }

    void joined(UUID shopId, UUID accountId, UUID invitationId, StaffProfile profile) {
        add(shopId, accountId, accountId, invitationId, Type.JOINED, null, profile);
    }

    private void add(
            UUID shopId,
            UUID actorId,
            UUID subjectId,
            UUID invitationId,
            Type type,
            StaffProfile before,
            StaffProfile after) {
        jdbc.update(
                """
                insert into identity.shop_team_events
                    (shop_id, id, actor_id, subject_id, invitation_id, type, old_profile, new_profile)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                shopId,
                UUID.randomUUID(),
                actorId,
                subjectId,
                invitationId,
                type.name(),
                before == null ? null : before.name(),
                after == null ? null : after.name());
    }
}
