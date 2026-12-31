package ci.butiki.identity.privacy;

import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.account.Role;
import ci.butiki.identity.privacy.DeletionRejectedException.Reason;
import ci.butiki.identity.session.SessionService;
import ci.butiki.messaging.ProcessedEvents;
import io.swagger.v3.oas.annotations.media.Schema;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Suppression d'un compte, pilotée par Identité : demande, délai d'annulation, effacement chez Commerce, puis
 * suppression du compte en dernier.
 *
 * <p>Les messages passent par l'outbox : une panne ne fait que retarder. Tant que Commerce n'a pas répondu « fait »,
 * la demande est republiée chaque jour, avec un nouvel identifiant ; refaire donne le même résultat.
 */
@Service
public class AccountDeletions {

    static final String REQUESTED_EVENT = "identity.account.erasure-requested";
    static final String CONSUMER = "identity.erasure-results";

    public enum Status {
        REQUESTED,
        RUNNING,
        BLOCKED,
        COMPLETED,
        CANCELLED
    }

    @Schema(name = "AccountDeletionRequest")
    public record View(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Status status,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant requestedAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant executeAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<String> reasons) {}

    /** @param available faux tant que la suppression des comptes n'est pas activée */
    @Schema(name = "AccountDeletion")
    public record State(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean available,

            View request) {}

    /** Rejeu après une restauration : ce qu'est devenu un compte dont la suppression était faite. */
    public enum Replay {
        /** Le compte n'est pas revenu : rien à faire. */
        ABSENT,
        /** La suppression repart. */
        STARTED,
        /** Compte de l'équipe : à traiter à la main. */
        REFUSED
    }

    /**
     * Comptes d'une liste encore présents.
     *
     * @param pending effacement en cours, ou en attente de Commerce
     * @param blocked effacement refusé ou jamais relancé
     */
    public record ReplayState(int pending, int blocked) {}

    private record Request(UUID id, UUID accountId, Status status, Instant announcedAt) {}

    private static final Logger log = LoggerFactory.getLogger(AccountDeletions.class);
    private static final Base64.Encoder TOKEN_ENCODING = Base64.getUrlEncoder().withoutPadding();

    private final AccountRepository accounts;
    private final AccountExports exports;
    private final SessionService sessions;
    private final IdentityOutbox outbox;
    private final DeletionNotices notices;
    private final ContactFingerprints fingerprints;
    private final DeletionProperties properties;
    private final JdbcTemplate jdbc;
    private final ProcessedEvents processed;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    AccountDeletions(
            AccountRepository accounts,
            AccountExports exports,
            SessionService sessions,
            IdentityOutbox outbox,
            DeletionNotices notices,
            ContactFingerprints fingerprints,
            DeletionProperties properties,
            JdbcTemplate jdbc,
            TransactionTemplate transaction,
            Clock clock) {
        this.accounts = accounts;
        this.exports = exports;
        this.sessions = sessions;
        this.outbox = outbox;
        this.notices = notices;
        this.fingerprints = fingerprints;
        this.properties = properties;
        this.jdbc = jdbc;
        this.processed = new ProcessedEvents(jdbc, "identity.processed_events");
        this.transaction = transaction;
        this.clock = clock;
    }

    /** Enregistre la demande et prévient le titulaire. Renvoie la date à partir de laquelle elle s'exécute. */
    public Instant request(UUID accountId) {
        if (!properties.deletionEnabled()) {
            throw new DeletionRejectedException(Reason.UNAVAILABLE);
        }
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = TOKEN_ENCODING.encodeToString(bytes);
        Instant now = now();
        Instant executeAt = now.plus(properties.deletionDelay());
        DeletionNotices.Contacts contacts = transaction.execute(tx -> {
            Account account = accounts.findById(accountId).orElseThrow();
            if (account.platformRole().isPresent()) {
                throw new DeletionRejectedException(Reason.PLATFORM_ROLE);
            }
            int inserted = jdbc.update(
                    """
                    insert into identity.privacy_requests
                        (id, account_id, status, requested_at, execute_at, cancel_token_hash)
                    values (?, ?, 'REQUESTED', ?, ?, ?)
                    on conflict (account_id) where status in ('REQUESTED', 'RUNNING') do nothing
                    """, UUID.randomUUID(), accountId, Timestamp.from(now), Timestamp.from(executeAt), hash(token));
            if (inserted == 0) {
                throw new DeletionRejectedException(Reason.ALREADY_REQUESTED);
            }
            return contacts(account);
        });
        notices.requested(contacts, executeAt, URI.create(properties.deletionCancelUrl() + "#" + token));
        return executeAt;
    }

    /** La dernière demande du compte, s'il y en a une. */
    public State state(UUID accountId) {
        View latest = jdbc
                .query(
                        """
                        select status, requested_at, execute_at, reasons from identity.privacy_requests
                        where account_id = ? order by requested_at desc limit 1
                        """,
                        (rs, row) -> new View(
                                Status.valueOf(rs.getString("status")),
                                rs.getTimestamp("requested_at").toInstant(),
                                rs.getTimestamp("execute_at").toInstant(),
                                strings(rs.getArray("reasons"))),
                        accountId)
                .stream()
                .findFirst()
                .orElse(null);
        return new State(properties.deletionEnabled(), latest);
    }

    /** Annule la demande en attente ; sans effet s'il n'y en a pas. Possible même si la suppression est désactivée. */
    public void cancel(UUID accountId) {
        transaction.executeWithoutResult(tx -> {
            int cancelled = jdbc.update(
                    "update identity.privacy_requests set status = 'CANCELLED' where account_id = ?"
                            + " and status = 'REQUESTED'",
                    accountId);
            if (cancelled == 0 && count(accountId, Status.RUNNING) > 0) {
                throw new DeletionRejectedException(Reason.STARTED);
            }
        });
    }

    /** Annulation par le lien reçu, sans connexion. Rejouable. */
    public void cancelByToken(String token) {
        if (token == null || token.isBlank()) {
            throw new DeletionRejectedException(Reason.UNKNOWN_LINK);
        }
        byte[] hash = hash(token);
        transaction.executeWithoutResult(tx -> {
            List<String> found = jdbc.queryForList(
                    "select status from identity.privacy_requests where cancel_token_hash = ? for update",
                    String.class,
                    (Object) hash);
            if (found.isEmpty()) {
                throw new DeletionRejectedException(Reason.UNKNOWN_LINK);
            }
            switch (Status.valueOf(found.getFirst())) {
                case REQUESTED ->
                    jdbc.update(
                            "update identity.privacy_requests set status = 'CANCELLED' where cancel_token_hash = ?",
                            (Object) hash);
                case RUNNING, COMPLETED -> throw new DeletionRejectedException(Reason.STARTED);
                case CANCELLED, BLOCKED -> {
                    // Rien à annuler.
                }
            }
        });
    }

    /** Contacts vérifiés et boutiques possédées, pour Commerce ; vide hors d'une demande en cours d'exécution. */
    public Optional<AccountExports.Subject> subjectOf(UUID requestId) {
        return jdbc
                .queryForList(
                        "select account_id from identity.privacy_requests where id = ? and status = 'RUNNING'",
                        UUID.class,
                        requestId)
                .stream()
                .findFirst()
                .map(exports::subject);
    }

    /** Lance les demandes arrivées à échéance et relance celles sans réponse. Rien tant que c'est désactivé. */
    public void advance() {
        if (!properties.deletionEnabled()) {
            return;
        }
        Instant now = now();
        jdbc.queryForList(
                        "select id from identity.privacy_requests where status = 'REQUESTED' and execute_at <= ?",
                        UUID.class,
                        Timestamp.from(now))
                .forEach(id -> safely(id, () -> start(id, now)));
        jdbc.queryForList(
                        "select id from identity.privacy_requests where status = 'RUNNING' and announced_at <= ?",
                        UUID.class,
                        Timestamp.from(now.minus(properties.announcementInterval())))
                .forEach(id -> safely(id, () -> announceAgain(id, now)));
    }

    /**
     * Relance une suppression déjà faite, pour un compte revenu avec la restauration d'une sauvegarde : la connexion
     * est fermée et Commerce est prévenu aussitôt, sans délai d'annulation. Vaut même quand la suppression est
     * désactivée. Sûr à rejouer.
     */
    public Replay replay(UUID accountId) {
        return transaction.execute(tx -> {
            Account account = accounts.findById(accountId).orElse(null);
            if (account == null) {
                return Replay.ABSENT;
            }
            if (account.platformRole().isPresent()) {
                return Replay.REFUSED;
            }
            Instant now = now();
            jdbc.update(
                    "update identity.privacy_requests set status = 'CANCELLED' where account_id = ?"
                            + " and status = 'REQUESTED'",
                    accountId);
            UUID requestId = jdbc
                    .queryForList(
                            "select id from identity.privacy_requests where account_id = ? and status = 'RUNNING'"
                                    + " for update",
                            UUID.class,
                            accountId)
                    .stream()
                    .findFirst()
                    .orElseGet(() -> insertRunning(accountId, now));
            account.startErasure();
            accounts.flush();
            sessions.closeAll(accountId);
            announce(requestId, accountId, now);
            return Replay.STARTED;
        });
    }

    /** Où en sont les comptes rejoués. */
    public ReplayState replayState(List<UUID> accountIds) {
        int pending = 0;
        int blocked = 0;
        for (UUID accountId : accountIds) {
            if (accounts.existsById(accountId)) {
                if (count(accountId, Status.RUNNING) > 0) {
                    pending++;
                } else {
                    blocked++;
                }
            }
        }
        return new ReplayState(pending, blocked);
    }

    /** Demandes non abouties reçues depuis plus longtemps que le délai d'alerte. */
    long overdue() {
        Long count = jdbc.queryForObject(
                "select count(*) from identity.privacy_requests where status in ('REQUESTED', 'RUNNING')"
                        + " and requested_at <= ?",
                Long.class,
                Timestamp.from(now().minus(properties.overdueAfter())));
        return count == null ? 0 : count;
    }

    private UUID insertRunning(UUID accountId, Instant now) {
        // Personne ne reçoit de lien d'annulation : l'empreinte d'un jeton aléatoire remplit la colonne.
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        UUID requestId = UUID.randomUUID();
        jdbc.update("""
                insert into identity.privacy_requests
                    (id, account_id, status, requested_at, execute_at, cancel_token_hash)
                values (?, ?, 'RUNNING', ?, ?, ?)
                """, requestId, accountId, Timestamp.from(now), Timestamp.from(now), bytes);
        return requestId;
    }

    private void start(UUID requestId, Instant now) {
        DeletionNotices.Contacts refused = transaction.execute(tx -> {
            Request request = lock(requestId, Status.REQUESTED);
            if (request == null) {
                return null;
            }
            Account account = accounts.findById(request.accountId()).orElse(null);
            if (account != null && account.platformRole().isPresent()) {
                block(requestId, List.of("platform-role"));
                return contacts(account);
            }
            jdbc.update("update identity.privacy_requests set status = 'RUNNING' where id = ?", requestId);
            announce(requestId, request.accountId(), now);
            return null;
        });
        if (refused != null) {
            notices.blocked(refused);
        }
    }

    private void announceAgain(UUID requestId, Instant now) {
        transaction.executeWithoutResult(tx -> {
            Request request = lock(requestId, Status.RUNNING);
            // Une autre instance vient peut-être de la relancer.
            if (request != null && !request.announcedAt().isAfter(now.minus(properties.announcementInterval()))) {
                announce(requestId, request.accountId(), now);
            }
        });
    }

    private void announce(UUID requestId, UUID accountId, Instant now) {
        outbox.publish(
                REQUESTED_EVENT, Map.of("requestId", requestId.toString(), "accountId", accountId.toString()), now);
        jdbc.update(
                "update identity.privacy_requests set announced_at = ? where id = ?", Timestamp.from(now), requestId);
    }

    /**
     * Applique la réponse de Commerce, dans une seule transaction avec la marque de l'événement : une nouvelle
     * livraison, une réponse en retard ou une demande déjà close ne changent rien.
     */
    public void apply(UUID eventId, ErasureOutcome outcome) {
        Runnable notice = transaction.execute(tx -> {
            if (!processed.markProcessed(CONSUMER, eventId)) {
                return null;
            }
            List<Request> found = jdbc.query(
                    "select id, account_id, status, announced_at from identity.privacy_requests where id = ?"
                            + " for update",
                    (rs, row) -> request(rs),
                    outcome.requestId());
            if (found.isEmpty()
                    || found.getFirst().status() != Status.RUNNING
                    || !found.getFirst().accountId().equals(outcome.accountId())) {
                return null;
            }
            Request request = found.getFirst();
            Account account = accounts.findById(request.accountId()).orElse(null);
            if (account == null) {
                complete(request.id());
                return null;
            }
            return switch (outcome.result()) {
                case REFUSED -> refuse(request, account, outcome.reasons());
                case WAITING -> await(request, account, outcome.reasons());
                case DONE -> erase(request, account, outcome.bannedMerchant());
            };
        });
        if (notice != null) {
            notice.run();
        }
    }

    private Runnable refuse(Request request, Account account, List<String> reasons) {
        account.abandonErasure();
        block(request.id(), reasons);
        DeletionNotices.Contacts contacts = contacts(account);
        return () -> notices.blocked(contacts);
    }

    private Runnable await(Request request, Account account, List<String> reasons) {
        account.startErasure();
        accounts.flush();
        sessions.closeAll(account.id());
        jdbc.update(
                "update identity.privacy_requests set reasons = ? where id = ?",
                reasons.toArray(String[]::new),
                request.id());
        return null;
    }

    private Runnable erase(Request request, Account account, boolean bannedMerchant) {
        // Une boutique ouverte depuis la publication : Commerce ne l'a pas vue, la relance en tiendra compte.
        Integer newShops = jdbc.queryForObject(
                "select count(*) from identity.shop_memberships where account_id = ? and role = ? and created_at > ?",
                Integer.class,
                account.id(),
                Role.SHOP_OWNER.name(),
                Timestamp.from(request.announcedAt()));
        if (newShops != null && newShops > 0) {
            return null;
        }
        if (account.platformRole().isPresent()) {
            return refuse(request, account, List.of("platform-role"));
        }
        DeletionNotices.Contacts contacts = contacts(account);
        if (bannedMerchant) {
            keepFingerprints(account);
        }
        account.startErasure();
        accounts.flush();
        // Les sessions fermées d'abord : leurs jetons d'accès encore valables sont refusés par la passerelle.
        sessions.closeAll(account.id());
        jdbc.update("delete from identity.accounts where id = ?", account.id());
        complete(request.id());
        return () -> notices.completed(contacts);
    }

    private void keepFingerprints(Account account) {
        account.phone().ifPresent(phone -> keep(fingerprints.of("phone", phone)));
        account.email().ifPresent(email -> keep(fingerprints.of("email", email)));
    }

    private void keep(byte[] fingerprint) {
        jdbc.update(
                "insert into identity.banned_contact_fingerprints (fingerprint, created_at) values (?, ?)"
                        + " on conflict (fingerprint) do update set created_at = excluded.created_at",
                fingerprint,
                Timestamp.from(now()));
    }

    /** Efface ce que la suppression a fini de justifier : marques d'événements et empreintes anciennes. */
    void purge() {
        Instant now = now();
        transaction.executeWithoutResult(tx -> {
            jdbc.update(
                    "delete from identity.processed_events where processed_at < ?",
                    Timestamp.from(now.minus(30, ChronoUnit.DAYS)));
            jdbc.update(
                    "delete from identity.banned_contact_fingerprints where created_at < ?",
                    Timestamp.from(now.atZone(ZoneOffset.UTC)
                            .minus(properties.fingerprintRetention())
                            .toInstant()));
        });
    }

    private void block(UUID requestId, List<String> reasons) {
        jdbc.update(
                "update identity.privacy_requests set status = 'BLOCKED', reasons = ? where id = ?",
                reasons.toArray(String[]::new),
                requestId);
    }

    private void complete(UUID requestId) {
        jdbc.update(
                "update identity.privacy_requests set status = 'COMPLETED', reasons = '{}', completed_at = ?"
                        + " where id = ?",
                Timestamp.from(now()),
                requestId);
    }

    private Request lock(UUID requestId, Status status) {
        return jdbc
                .query(
                        "select id, account_id, status, announced_at from identity.privacy_requests"
                                + " where id = ? and status = ? for update skip locked",
                        (rs, row) -> request(rs),
                        requestId,
                        status.name())
                .stream()
                .findFirst()
                .orElse(null);
    }

    private static Request request(ResultSet rs) throws SQLException {
        Timestamp announced = rs.getTimestamp("announced_at");
        return new Request(
                rs.getObject("id", UUID.class),
                rs.getObject("account_id", UUID.class),
                Status.valueOf(rs.getString("status")),
                announced == null ? null : announced.toInstant());
    }

    private int count(UUID accountId, Status status) {
        Integer count = jdbc.queryForObject(
                "select count(*) from identity.privacy_requests where account_id = ? and status = ?",
                Integer.class,
                accountId,
                status.name());
        return count == null ? 0 : count;
    }

    private static void safely(UUID requestId, Runnable step) {
        try {
            step.run();
        } catch (RuntimeException e) {
            // Une demande en échec ne bloque pas les autres ; elle sera reprise au prochain passage.
            log.warn("Suppression {} non avancée ({})", requestId, e.getClass().getSimpleName());
        }
    }

    private static DeletionNotices.Contacts contacts(Account account) {
        return new DeletionNotices.Contacts(
                account.email().orElse(null), account.phone().orElse(null), account.locale());
    }

    private static List<String> strings(Array value) throws SQLException {
        return value == null ? List.of() : List.of((String[]) value.getArray());
    }

    /** SHA-256 suffit : un jeton de 256 bits aléatoires ne se devine pas. */
    private static byte[] hash(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** À la précision de la base : une date relue est la même. */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
