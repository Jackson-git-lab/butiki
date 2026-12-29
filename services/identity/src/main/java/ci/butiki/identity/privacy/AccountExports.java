package ci.butiki.identity.privacy;

import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.account.Role;
import ci.butiki.identity.mfa.MfaService;
import io.swagger.v3.oas.annotations.media.Schema;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ce qu'Identité sait d'un compte, pour son titulaire : ni secret, ni empreinte de jeton ou d'adresse IP, ni
 * identifiant d'une autre personne.
 */
@Service
public class AccountExports {

    /** Contacts vérifiés seulement : les autres services ne doivent rien chercher avec un contact saisi. */
    public record Subject(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID accountId,

            String phone,
            String email,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<UUID> ownedShopIds) {}

    @Schema(name = "AccountExport")
    public record Export(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant exportedAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Profile account,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean twoStepEnabled,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<ExternalAccount> externalAccounts,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Device> sessions,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Consent> consents,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Membership> shops,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<SecurityEntry> securityEvents) {}

    @Schema(name = "ExportedAccount")
    public record Profile(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            String phone,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean phoneVerified,

            String email,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean emailVerified,

            String displayName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String locale,

            String platformRole,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant createdAt) {}

    @Schema(name = "ExportedExternalAccount")
    public record ExternalAccount(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String provider,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String subject,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant linkedAt) {}

    @Schema(name = "ExportedSession")
    public record Device(
            String userAgent,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<String> signInMethods,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant createdAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant lastUsedAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant expiresAt,

            Instant revokedAt) {}

    @Schema(name = "ExportedConsent")
    public record Consent(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String channel,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean granted,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant changedAt) {}

    @Schema(name = "ExportedMembership")
    public record Membership(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID shopId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String role,

            String staffProfile,
            String shopName,
            String displayName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant since) {}

    @Schema(name = "ExportedSecurityEvent")
    public record SecurityEntry(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String type,

            String userAgent,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant at) {}

    private final AccountRepository accounts;
    private final MfaService mfa;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    AccountExports(AccountRepository accounts, MfaService mfa, JdbcTemplate jdbc, Clock clock) {
        this.accounts = accounts;
        this.mfa = mfa;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Subject subject(UUID accountId) {
        Account account = accounts.findById(accountId).orElseThrow();
        List<UUID> owned = jdbc.queryForList(
                "select shop_id from identity.shop_memberships where account_id = ? and role = ? order by created_at",
                UUID.class,
                accountId,
                Role.SHOP_OWNER.name());
        return new Subject(
                accountId,
                account.isPhoneVerified() ? account.phone().orElse(null) : null,
                account.isEmailVerified() ? account.email().orElse(null) : null,
                owned);
    }

    @Transactional(readOnly = true)
    public Export of(UUID accountId) {
        Account account = accounts.findById(accountId).orElseThrow();
        var profile = new Profile(
                account.id(),
                account.phone().orElse(null),
                account.isPhoneVerified(),
                account.email().orElse(null),
                account.isEmailVerified(),
                account.displayName().orElse(null),
                account.locale(),
                account.platformRole().map(Enum::name).orElse(null),
                account.createdAt());
        return new Export(
                clock.instant(),
                profile,
                mfa.isEnabled(accountId),
                jdbc.query(
                        "select provider, subject, created_at from identity.external_logins where account_id = ?"
                                + " order by created_at",
                        (rs, row) -> new ExternalAccount(
                                rs.getString("provider"), rs.getString("subject"), instant(rs, "created_at")),
                        accountId),
                jdbc.query(
                        "select user_agent, amr, created_at, last_used_at, expires_at, revoked_at"
                                + " from identity.sessions where account_id = ? order by created_at desc",
                        (rs, row) -> new Device(
                                rs.getString("user_agent"),
                                strings(rs, "amr"),
                                instant(rs, "created_at"),
                                instant(rs, "last_used_at"),
                                instant(rs, "expires_at"),
                                instant(rs, "revoked_at")),
                        accountId),
                jdbc.query(
                        "select channel, granted, changed_at from identity.account_consents where account_id = ?"
                                + " order by channel",
                        (rs, row) -> new Consent(
                                rs.getString("channel"), rs.getBoolean("granted"), instant(rs, "changed_at")),
                        accountId),
                jdbc.query(
                        "select shop_id, role, staff_profile, shop_name, display_name, created_at"
                                + " from identity.shop_memberships where account_id = ? order by created_at",
                        (rs, row) -> new Membership(
                                rs.getObject("shop_id", UUID.class),
                                rs.getString("role"),
                                rs.getString("staff_profile"),
                                rs.getString("shop_name"),
                                rs.getString("display_name"),
                                instant(rs, "created_at")),
                        accountId),
                jdbc.query(
                        "select type, user_agent, created_at from identity.security_events where account_id = ?"
                                + " order by created_at desc",
                        (rs, row) -> new SecurityEntry(
                                rs.getString("type"), rs.getString("user_agent"), instant(rs, "created_at")),
                        accountId));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static List<String> strings(ResultSet rs, String column) throws SQLException {
        Array value = rs.getArray(column);
        return value == null ? List.of() : List.of((String[]) value.getArray());
    }
}
