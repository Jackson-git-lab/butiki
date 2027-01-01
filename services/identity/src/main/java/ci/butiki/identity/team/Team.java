package ci.butiki.identity.team;

import ci.butiki.identity.account.Role;
import ci.butiki.identity.account.StaffProfile;
import ci.butiki.identity.session.StaleTokens;
import ci.butiki.identity.team.TeamRejectedException.Reason;
import io.swagger.v3.oas.annotations.media.Schema;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Membres de l'équipe d'une boutique. Un retrait ou un changement de profil périme les jetons du compte après le
 * commit : il prend effet à la requête suivante, sans fermer ses sessions.
 */
@Service
public class Team {

    @Schema(name = "TeamMember")
    public record Member(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID accountId,

            String displayName,
            StaffProfile profile,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant since) {}

    /**
     * @param contact adresse e-mail ou numéro invité, saisi par le propriétaire
     * @param resendsLeft renvois encore possibles
     */
    @Schema(name = "TeamInvitation")
    public record Invitation(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String displayName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            StaffProfile profile,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String contact,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant expiresAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int resendsLeft) {}

    @Schema(name = "Team")
    public record View(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Member> members,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Invitation> invitations) {}

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final StaleTokens staleTokens;
    private final TeamEvents events;
    private final TeamProperties properties;
    private final Clock clock;

    Team(
            JdbcTemplate jdbc,
            TransactionTemplate transaction,
            StaleTokens staleTokens,
            TeamEvents events,
            TeamProperties properties,
            Clock clock) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.staleTokens = staleTokens;
        this.events = events;
        this.properties = properties;
        this.clock = clock;
    }

    /** Employés et invitations encore valables. */
    public View of(UUID shopId) {
        List<Member> members = jdbc.query(
                "select account_id, display_name, staff_profile, created_at from identity.shop_memberships"
                        + " where shop_id = ? and role = ? order by created_at",
                (rs, row) -> new Member(
                        rs.getObject("account_id", UUID.class),
                        rs.getString("display_name"),
                        profile(rs.getString("staff_profile")),
                        rs.getTimestamp("created_at").toInstant()),
                shopId,
                Role.SHOP_STAFF.name());
        List<Invitation> invitations = jdbc.query(
                "select id, display_name, staff_profile, coalesce(email, phone) as contact, expires_at, send_count"
                        + " from identity.shop_invitations where shop_id = ? and status = 'PENDING' and expires_at > ?"
                        + " order by created_at",
                (rs, row) -> new Invitation(
                        rs.getObject("id", UUID.class),
                        rs.getString("display_name"),
                        profile(rs.getString("staff_profile")),
                        rs.getString("contact"),
                        rs.getTimestamp("expires_at").toInstant(),
                        Math.max(0, properties.maxResends() + 1 - rs.getInt("send_count"))),
                shopId,
                Timestamp.from(clock.instant()));
        return new View(members, invitations);
    }

    /** @return vrai si le changement vaut dès la prochaine requête de l'employé */
    public boolean changeProfile(UUID shopId, UUID ownerId, UUID accountId, StaffProfile profile) {
        transaction.executeWithoutResult(tx -> {
            Locked member = lock(shopId, accountId);
            if (member == null) {
                throw new TeamRejectedException(Reason.UNKNOWN_MEMBER);
            }
            requireStaff(member);
            if (member.profile() == profile) {
                return;
            }
            jdbc.update(
                    "update identity.shop_memberships set staff_profile = ? where shop_id = ? and account_id = ?",
                    profile.name(),
                    shopId,
                    accountId);
            events.member(shopId, ownerId, accountId, TeamEvents.Type.PROFILE_CHANGED, member.profile(), profile);
        });
        // Même sans changement : la demande rejouée repérime les jetons, la première fois ayant pu échouer.
        return staleTokens.mark(accountId);
    }

    /** Retire un employé. Rejouable : un second appel repérime les jetons. */
    public boolean remove(UUID shopId, UUID ownerId, UUID accountId) {
        return end(shopId, ownerId, accountId, TeamEvents.Type.REMOVED);
    }

    /** L'employé quitte la boutique. */
    public boolean leave(UUID shopId, UUID accountId) {
        return end(shopId, accountId, accountId, TeamEvents.Type.LEFT);
    }

    private boolean end(UUID shopId, UUID actorId, UUID accountId, TeamEvents.Type type) {
        boolean gone = transaction.execute(tx -> {
            Locked member = lock(shopId, accountId);
            if (member == null) {
                return wasMember(shopId, accountId);
            }
            requireStaff(member);
            jdbc.update(
                    "delete from identity.shop_memberships where shop_id = ? and account_id = ?", shopId, accountId);
            events.member(shopId, actorId, accountId, type, member.profile(), null);
            return true;
        });
        // Un compte qui n'a jamais été dans l'équipe n'a rien à périmer.
        return !gone || staleTokens.mark(accountId);
    }

    private record Locked(Role role, StaffProfile profile) {}

    private Locked lock(UUID shopId, UUID accountId) {
        return jdbc
                .query(
                        "select role, staff_profile from identity.shop_memberships where shop_id = ?"
                                + " and account_id = ? for update",
                        (rs, row) ->
                                new Locked(Role.valueOf(rs.getString("role")), profile(rs.getString("staff_profile"))),
                        shopId,
                        accountId)
                .stream()
                .findFirst()
                .orElse(null);
    }

    private boolean wasMember(UUID shopId, UUID accountId) {
        Integer ended = jdbc.queryForObject(
                "select count(*) from identity.shop_team_events where shop_id = ? and subject_id = ?"
                        + " and type in ('REMOVED', 'LEFT')",
                Integer.class,
                shopId,
                accountId);
        return ended != null && ended > 0;
    }

    private static void requireStaff(Locked member) {
        if (member.role() != Role.SHOP_STAFF) {
            throw new TeamRejectedException(Reason.OWNER);
        }
    }

    private static StaffProfile profile(String value) {
        return value == null ? null : StaffProfile.valueOf(value);
    }
}
