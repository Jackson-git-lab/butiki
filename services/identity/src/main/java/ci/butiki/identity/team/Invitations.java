package ci.butiki.identity.team;

import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.account.Emails;
import ci.butiki.identity.account.PhoneNumbers;
import ci.butiki.identity.account.Role;
import ci.butiki.identity.account.StaffProfile;
import ci.butiki.identity.team.TeamRejectedException.Reason;
import io.swagger.v3.oas.annotations.media.Schema;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Invitations d'employés : un jeton aléatoire de 256 bits, dont seule l'empreinte est gardée, valable quelques jours et
 * utilisable une fois. Le lien ne suffit pas : le compte qui accepte doit avoir vérifié l'adresse ou le numéro invité.
 *
 * <p>Les réponses ne disent jamais si un contact a déjà un compte.
 */
@Service
public class Invitations {

    private static final Base64.Encoder TOKEN_ENCODING = Base64.getUrlEncoder().withoutPadding();
    private static final int NAME_MAX_LENGTH = 80;

    /**
     * @param link lien à partager, rendu une seule fois
     * @param emailed le lien est parti par e-mail ou SMS
     */
    @Schema(name = "InvitationSent")
    public record Sent(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID invitationId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String link,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant expiresAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean emailed) {}

    /** Ce que montre un lien avant d'être accepté. */
    @Schema(name = "InvitationPreview")
    public record Preview(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String shopName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            StaffProfile profile,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String contact,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant expiresAt) {}

    private record Pending(
            UUID shopId,
            UUID id,
            String email,
            String phone,
            String displayName,
            String shopName,
            StaffProfile profile,
            int sendCount,
            Instant lastSentAt,
            Instant expiresAt) {}

    private final AccountRepository accounts;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final TeamLimits limits;
    private final TeamEvents events;
    private final TeamNotices notices;
    private final TeamProperties properties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    Invitations(
            AccountRepository accounts,
            JdbcTemplate jdbc,
            TransactionTemplate transaction,
            TeamLimits limits,
            TeamEvents events,
            TeamNotices notices,
            TeamProperties properties,
            Clock clock) {
        this.accounts = accounts;
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.limits = limits;
        this.events = events;
        this.notices = notices;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * @param maxStaff plafond de l'offre, donné par Commerce ; {@code null} : sans plafond
     */
    public Sent invite(
            UUID shopId,
            UUID ownerId,
            String rawEmail,
            String rawPhone,
            String rawName,
            StaffProfile profile,
            String shopName,
            Integer maxStaff) {
        boolean byEmail = rawEmail != null && !rawEmail.isBlank();
        boolean byPhone = rawPhone != null && !rawPhone.isBlank();
        if (byEmail == byPhone) {
            throw new TeamRejectedException(Reason.INVALID_CONTACT);
        }
        String email = byEmail ? normalizeEmail(rawEmail) : null;
        String phone = byPhone ? normalizePhone(rawPhone) : null;
        String name = rawName == null ? "" : rawName.strip();
        if (name.isEmpty() || name.length() > NAME_MAX_LENGTH) {
            throw new TeamRejectedException(Reason.INVALID_NAME);
        }
        limits.countSend(shopId);

        String token = newToken();
        UUID id = UUID.randomUUID();
        Instant now = now();
        Instant expiresAt = now.plus(properties.invitationTtl());
        boolean english = transaction.execute(tx -> {
            lockOwner(shopId, ownerId);
            if (isMember(shopId, email, phone)) {
                throw new TeamRejectedException(Reason.ALREADY_MEMBER);
            }
            closeExpired(shopId, now);
            if (maxStaff != null && placesUsed(shopId, now) >= maxStaff) {
                // Une invitation déjà en attente pour ce contact garde son message.
                if (isPending(shopId, email, phone)) {
                    throw new TeamRejectedException(Reason.ALREADY_INVITED);
                }
                throw new TeamRejectedException(Reason.LIMIT_REACHED);
            }
            int inserted = jdbc.update(
                    """
                    insert into identity.shop_invitations
                        (shop_id, id, token_hash, email, phone, display_name, shop_name, staff_profile, invited_by,
                         last_sent_at, expires_at)
                    values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    on conflict do nothing
                    """,
                    shopId,
                    id,
                    hash(token),
                    email,
                    phone,
                    name,
                    shopName,
                    profile.name(),
                    ownerId,
                    Timestamp.from(now),
                    Timestamp.from(expiresAt));
            if (inserted == 0) {
                throw new TeamRejectedException(Reason.ALREADY_INVITED);
            }
            events.invitation(shopId, ownerId, id, TeamEvents.Type.INVITED, profile);
            return isEnglish(ownerId);
        });
        String link = link(token);
        boolean emailed = notices.invited(email, phone, shopName, profile, link, english);
        return new Sent(id, link, expiresAt, emailed);
    }

    /** Nouveau lien pour une invitation en attente : l'ancien ne vaut plus rien. */
    public Sent resend(UUID shopId, UUID ownerId, UUID invitationId) {
        limits.countSend(shopId);
        String token = newToken();
        Instant now = now();
        Instant expiresAt = now.plus(properties.invitationTtl());
        record Resent(Pending invitation, boolean english) {}
        Resent resent = transaction.execute(tx -> {
            lockOwner(shopId, ownerId);
            Pending pending = find(
                            "where shop_id = ? and id = ? and status = 'PENDING' and expires_at > ? for update",
                            shopId,
                            invitationId,
                            Timestamp.from(now))
                    .stream()
                    .findFirst()
                    .orElseThrow(() -> new TeamRejectedException(Reason.UNKNOWN_INVITATION));
            if (pending.sendCount() > properties.maxResends()) {
                throw new TeamRejectedException(Reason.RESEND_LIMIT);
            }
            Duration wait = Duration.between(now, pending.lastSentAt().plus(properties.resendDelay()));
            if (wait.isPositive()) {
                throw new TeamRejectedException(Reason.RESEND_TOO_SOON, wait);
            }
            jdbc.update(
                    "update identity.shop_invitations set token_hash = ?, send_count = send_count + 1,"
                            + " last_sent_at = ?, expires_at = ? where shop_id = ? and id = ?",
                    hash(token),
                    Timestamp.from(now),
                    Timestamp.from(expiresAt),
                    shopId,
                    invitationId);
            events.invitation(shopId, ownerId, invitationId, TeamEvents.Type.RESENT, pending.profile());
            return new Resent(pending, isEnglish(ownerId));
        });
        Pending invitation = resent.invitation();
        String link = link(token);
        boolean emailed = notices.invited(
                invitation.email(),
                invitation.phone(),
                invitation.shopName(),
                invitation.profile(),
                link,
                resent.english());
        return new Sent(invitationId, link, expiresAt, emailed);
    }

    /** Annule une invitation en attente et efface son contact ; sans effet si elle est déjà annulée. */
    public void cancel(UUID shopId, UUID ownerId, UUID invitationId) {
        transaction.executeWithoutResult(tx -> {
            int cancelled = jdbc.update(
                    "update identity.shop_invitations set status = 'CANCELLED', email = null, phone = null"
                            + " where shop_id = ? and id = ? and status = 'PENDING'",
                    shopId,
                    invitationId);
            if (cancelled == 1) {
                events.invitation(shopId, ownerId, invitationId, TeamEvents.Type.CANCELLED, null);
                return;
            }
            Integer known = jdbc.queryForObject(
                    "select count(*) from identity.shop_invitations where shop_id = ? and id = ?"
                            + " and status = 'CANCELLED'",
                    Integer.class,
                    shopId,
                    invitationId);
            if (known == null || known == 0) {
                throw new TeamRejectedException(Reason.UNKNOWN_INVITATION);
            }
        });
    }

    /**
     * La boutique a fermé : les invitations en attente créées avant ne valent plus rien, même après une réouverture.
     * Rejouable, et sans effet sur les invitations créées depuis.
     */
    public void cancelSentBefore(UUID shopId, Instant closedAt) {
        transaction.executeWithoutResult(tx -> jdbc.query(
                        "update identity.shop_invitations set status = 'CANCELLED', email = null, phone = null"
                                + " where shop_id = ? and status = 'PENDING' and created_at <= ?"
                                + " returning id, invited_by",
                        (rs, row) ->
                                new UUID[] {rs.getObject("id", UUID.class), rs.getObject("invited_by", UUID.class)},
                        shopId,
                        Timestamp.from(closedAt))
                // Notée au nom de qui avait invité : la fermeture est sa décision, pas celle d'un service.
                .forEach(cancelled ->
                        events.invitation(shopId, cancelled[1], cancelled[0], TeamEvents.Type.CANCELLED, null)));
    }

    public Preview preview(String token, String clientIp) {
        limits.countPreview(clientIp);
        Pending pending = find(
                        "where token_hash = ? and status = 'PENDING' and expires_at > ?",
                        hashOf(token),
                        Timestamp.from(now()))
                .stream()
                .findFirst()
                .orElseThrow(() -> new TeamRejectedException(Reason.UNKNOWN_INVITATION));
        String contact = pending.email() != null ? maskEmail(pending.email()) : maskPhone(pending.phone());
        return new Preview(pending.shopName(), pending.profile(), contact, pending.expiresAt());
    }

    /**
     * Fait du compte connecté un employé de la boutique qui l'a invité. L'invitation passe {@code ACCEPTED} dans la
     * même transaction que l'appartenance : elle ne sert qu'une fois.
     *
     * @return la boutique rejointe
     */
    public UUID accept(UUID accountId, String token) {
        limits.countAcceptance(accountId);
        byte[] hash = hashOf(token);
        record Joined(UUID shopId, String ownerEmail, String name, String shopName, boolean english) {}
        Joined joined = transaction.execute(tx -> {
            Pending pending = find(
                            "where token_hash = ? and status = 'PENDING' and expires_at > ? for update",
                            hash,
                            Timestamp.from(now()))
                    .stream()
                    .findFirst()
                    .orElseThrow(() -> new TeamRejectedException(Reason.UNKNOWN_INVITATION));
            Account account = accounts.findById(accountId).orElseThrow();
            if (!account.isActive()) {
                throw new TeamRejectedException(Reason.ACCOUNT_SUSPENDED);
            }
            boolean matches = pending.email() != null
                    ? account.isEmailVerified()
                            && account.email().filter(pending.email()::equals).isPresent()
                    : account.isPhoneVerified()
                            && account.phone().filter(pending.phone()::equals).isPresent();
            if (!matches) {
                throw new TeamRejectedException(Reason.WRONG_ACCOUNT);
            }
            int added = jdbc.update(
                    """
                    insert into identity.shop_memberships
                        (shop_id, account_id, role, staff_profile, display_name, shop_name)
                    values (?, ?, ?, ?, ?, ?)
                    on conflict do nothing
                    """,
                    pending.shopId(),
                    accountId,
                    Role.SHOP_STAFF.name(),
                    pending.profile().name(),
                    pending.displayName(),
                    pending.shopName());
            if (added == 0) {
                throw new TeamRejectedException(Reason.ALREADY_MEMBER);
            }
            jdbc.update(
                    "update identity.shop_invitations set status = 'ACCEPTED', email = null, phone = null,"
                            + " accepted_by = ? where shop_id = ? and id = ?",
                    accountId,
                    pending.shopId(),
                    pending.id());
            events.joined(pending.shopId(), accountId, pending.id(), pending.profile());
            Account owner = jdbc
                    .queryForList(
                            "select account_id from identity.shop_memberships where shop_id = ? and role = ?",
                            UUID.class,
                            pending.shopId(),
                            Role.SHOP_OWNER.name())
                    .stream()
                    .findFirst()
                    .flatMap(accounts::findById)
                    .orElse(null);
            return new Joined(
                    pending.shopId(),
                    owner == null ? null : owner.email().orElse(null),
                    pending.displayName(),
                    pending.shopName(),
                    owner != null && "en".equals(owner.locale()));
        });
        notices.joined(joined.ownerEmail(), joined.name(), joined.shopName(), joined.english());
        return joined.shopId();
    }

    /**
     * Vérifie que le compte est bien le propriétaire et verrouille sa ligne : deux invitations simultanées ne peuvent
     * pas prendre la même dernière place.
     */
    private void lockOwner(UUID shopId, UUID ownerId) {
        List<UUID> owner = jdbc.queryForList(
                "select account_id from identity.shop_memberships where shop_id = ? and account_id = ? and role = ?"
                        + " for update",
                UUID.class,
                shopId,
                ownerId,
                Role.SHOP_OWNER.name());
        if (owner.isEmpty()) {
            throw new TeamRejectedException(Reason.NOT_OWNER);
        }
    }

    private boolean isMember(UUID shopId, String email, String phone) {
        Integer members = jdbc.queryForObject(
                "select count(*) from identity.shop_memberships m join identity.accounts a on a.id = m.account_id"
                        + " where m.shop_id = ? and (a.email = ? or a.phone = ?)",
                Integer.class,
                shopId,
                email,
                phone);
        return members != null && members > 0;
    }

    private boolean isPending(UUID shopId, String email, String phone) {
        Integer pending = jdbc.queryForObject(
                "select count(*) from identity.shop_invitations where shop_id = ? and status = 'PENDING'"
                        + " and (email = ? or phone = ?)",
                Integer.class,
                shopId,
                email,
                phone);
        return pending != null && pending > 0;
    }

    /** Une invitation expirée ne prend plus de place et ne bloque pas une nouvelle invitation du même contact. */
    private void closeExpired(UUID shopId, Instant now) {
        jdbc.update(
                "update identity.shop_invitations set status = 'EXPIRED', email = null, phone = null"
                        + " where shop_id = ? and status = 'PENDING' and expires_at <= ?",
                shopId,
                Timestamp.from(now));
    }

    /** Employés et invitations en attente, lus d'un seul regard : une acceptation simultanée n'est pas comptée deux fois. */
    private long placesUsed(UUID shopId, Instant now) {
        Long used = jdbc.queryForObject(
                "select (select count(*) from identity.shop_memberships where shop_id = ? and role = ?)"
                        + " + (select count(*) from identity.shop_invitations where shop_id = ?"
                        + " and status = 'PENDING' and expires_at > ?)",
                Long.class,
                shopId,
                Role.SHOP_STAFF.name(),
                shopId,
                Timestamp.from(now));
        return used == null ? 0 : used;
    }

    private List<Pending> find(String clause, Object... args) {
        return jdbc.query(
                "select shop_id, id, email, phone, display_name, shop_name, staff_profile, send_count, last_sent_at,"
                        + " expires_at"
                        + " from identity.shop_invitations " + clause,
                (rs, row) -> new Pending(
                        rs.getObject("shop_id", UUID.class),
                        rs.getObject("id", UUID.class),
                        rs.getString("email"),
                        rs.getString("phone"),
                        rs.getString("display_name"),
                        rs.getString("shop_name"),
                        StaffProfile.valueOf(rs.getString("staff_profile")),
                        rs.getInt("send_count"),
                        rs.getTimestamp("last_sent_at").toInstant(),
                        rs.getTimestamp("expires_at").toInstant()),
                args);
    }

    private boolean isEnglish(UUID accountId) {
        return accounts.findById(accountId)
                .map(account -> "en".equals(Locale.of(account.locale()).getLanguage()))
                .orElse(false);
    }

    /** Le jeton est dans le fragment : il n'arrive ni dans les journaux du serveur ni dans {@code Referer}. */
    private String link(String token) {
        return properties.backofficeUrl() + "/invitation#" + token;
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return TOKEN_ENCODING.encodeToString(bytes);
    }

    private static byte[] hashOf(String token) {
        if (token == null || token.isBlank()) {
            throw new TeamRejectedException(Reason.UNKNOWN_INVITATION);
        }
        return hash(token);
    }

    private static byte[] hash(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String normalizeEmail(String raw) {
        try {
            return Emails.normalize(raw);
        } catch (IllegalArgumentException e) {
            throw new TeamRejectedException(Reason.INVALID_CONTACT);
        }
    }

    private static String normalizePhone(String raw) {
        try {
            return PhoneNumbers.normalize(raw);
        } catch (IllegalArgumentException e) {
            throw new TeamRejectedException(Reason.INVALID_CONTACT);
        }
    }

    static String maskEmail(String email) {
        int at = email.indexOf('@');
        return email.substring(0, 1) + "***" + email.substring(at);
    }

    static String maskPhone(String phone) {
        return phone.substring(0, 4) + "******" + phone.substring(phone.length() - 2);
    }
}
