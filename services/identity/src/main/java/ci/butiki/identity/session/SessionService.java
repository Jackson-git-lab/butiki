package ci.butiki.identity.session;

import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.account.Role;
import ci.butiki.identity.account.ShopMembership;
import ci.butiki.identity.account.ShopMembershipRepository;
import ci.butiki.identity.mfa.Caller;
import ci.butiki.identity.mfa.MfaService;
import ci.butiki.identity.mfa.SecurityEvents;
import ci.butiki.identity.session.Session.RevokedReason;
import ci.butiki.identity.session.Session.Scope;
import ci.butiki.identity.session.SessionRejectedException.Reason;
import ci.butiki.identity.token.AccessTokens;
import ci.butiki.identity.token.AccessTokens.AccessToken;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Ouvre, renouvelle et ferme les sessions.
 *
 * <p>À chaque rafraîchissement, le jeton présenté est échangé contre un nouveau (rotation) et ne vaut plus rien. Si
 * un jeton déjà échangé revient, deux personnes détiennent la même session : on ne sait pas laquelle est légitime,
 * donc toute la session est fermée et chacun doit se reconnecter.
 */
@Service
public class SessionService {

    private static final Logger log = LoggerFactory.getLogger(SessionService.class);
    private static final Base64.Encoder TOKEN_ENCODING = Base64.getUrlEncoder().withoutPadding();
    private static final int TOKEN_BYTES = 32;
    private static final int USER_AGENT_MAX_LENGTH = 255;

    /** Jetons remis au navigateur. */
    public record Tokens(UUID accountId, AccessToken accessToken, String refreshToken, Instant refreshExpiresAt) {}

    private final SessionProperties properties;
    private final SessionRepository sessions;
    private final RefreshTokenRepository refreshTokens;
    private final AccountRepository accounts;
    private final ShopMembershipRepository memberships;
    private final AccessTokens accessTokens;
    private final RevokedSessions revokedSessions;
    private final MfaService mfa;
    private final SecurityEvents securityEvents;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    SessionService(
            SessionProperties properties,
            SessionRepository sessions,
            RefreshTokenRepository refreshTokens,
            AccountRepository accounts,
            ShopMembershipRepository memberships,
            AccessTokens accessTokens,
            RevokedSessions revokedSessions,
            MfaService mfa,
            SecurityEvents securityEvents,
            TransactionTemplate transaction,
            Clock clock) {
        this.properties = properties;
        this.sessions = sessions;
        this.refreshTokens = refreshTokens;
        this.accounts = accounts;
        this.memberships = memberships;
        this.accessTokens = accessTokens;
        this.revokedSessions = revokedSessions;
        this.mfa = mfa;
        this.securityEvents = securityEvents;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * Second facteur à vérifier avant d'élever une session. Appelé hors transaction de session, après les contrôles
     * de la session et avant que le jeton de rafraîchissement soit consommé : un code faux ne fait pas tourner les
     * jetons. {@code stepUp} : la session était déjà complète (réauthentification).
     */
    @FunctionalInterface
    public interface SecondFactor {
        Proof verify(UUID accountId, UUID sessionId, boolean stepUp);
    }

    /** Second facteur accepté : valeur d'{@code amr} ({@code otp} ou {@code recovery}) et codes de secours restants. */
    public record Proof(String factor, int recoveryCodesRemaining) {}

    /** Jetons de la session élevée, et ce qu'a prouvé le second facteur. */
    public record Elevated(Tokens tokens, Proof proof) {}

    /**
     * Après une connexion réussie : nouvelle session sur cet appareil.
     *
     * @param amr première méthode d'authentification : {@code sms}, {@code email} ou {@code google}
     */
    @Transactional
    public Tokens open(UUID accountId, String userAgent, String amr) {
        return open(accountId, userAgent, amr, Scope.FULL);
    }

    /** Comme {@link #open(UUID, String, String)}, avec la portée demandée. */
    @Transactional
    public Tokens open(UUID accountId, String userAgent, String amr, Scope scope) {
        Account account = accounts.findById(accountId).orElseThrow();
        Instant now = clock.instant();
        Optional<ShopMembership> shop = scope == Scope.STOREFRONT ? Optional.empty() : defaultShop(accountId);
        Session session = sessions.save(Session.open(
                accountId,
                shop.map(ShopMembership::shopId).orElse(null),
                truncate(userAgent),
                amr,
                scope,
                now,
                now.plus(properties.refreshTokenTtl())));
        return issue(account, session, shop, now, now);
    }

    /** Échange un jeton de rafraîchissement contre une nouvelle paire de jetons. */
    @Transactional(noRollbackFor = SessionRejectedException.class)
    public Tokens refresh(String rawToken) {
        Instant now = clock.instant();
        Presented presented = check(rawToken, now).orRejection();
        if (refreshTokens.markUsed(presented.hash(), now) == 0) {
            // Une autre requête vient d'échanger ce jeton, entre notre lecture et notre écriture.
            throw rejected(Reason.SUPERSEDED);
        }
        return renew(presented.account(), presented.session(), now);
    }

    /**
     * Passe la session sur une autre boutique du compte. Mêmes contrôles que {@link #refresh} ; un refus
     * d'appartenance ne consomme pas le jeton.
     */
    @Transactional(noRollbackFor = SessionRejectedException.class)
    public Tokens switchShop(String rawToken, UUID shopId) {
        Instant now = clock.instant();
        Presented presented = check(rawToken, now).orRejection();
        // Une session de vitrine n'entre dans aucune boutique, même celle dont le compte est propriétaire.
        boolean member = presented.session().scope() != Scope.STOREFRONT
                && memberships.lockByAccountId(presented.account().id()).stream()
                        .anyMatch(m -> m.shopId().equals(shopId));
        if (!member) {
            throw rejected(Reason.NOT_MEMBER);
        }
        if (refreshTokens.markUsed(presented.hash(), now) == 0) {
            throw rejected(Reason.SUPERSEDED);
        }
        presented.session().changeShop(shopId);
        return renew(presented.account(), presented.session(), now);
    }

    /**
     * Saisie du second facteur : élève la session du jeton (ou, si elle est déjà complète, renouvelle sa dernière
     * authentification) et renvoie de nouveaux jetons. Mêmes contrôles que {@link #refresh}. Ordre : la session, puis
     * le code, puis seulement le jeton de rafraîchissement.
     */
    public Elevated elevate(String rawToken, SecondFactor factor) {
        Instant checkedAt = clock.instant();
        Presented presented =
                transaction.execute(status -> check(rawToken, checkedAt)).orRejection();
        UUID sessionId = presented.session().id();
        boolean stepUp = presented.session().hasMfa();
        Proof proof = factor.verify(presented.account().id(), sessionId, stepUp);
        return transaction.execute(status -> {
            Instant now = clock.instant();
            Session session = sessions.findById(sessionId).orElseThrow(() -> rejected(Reason.INVALID));
            if (session.isRevoked()) {
                throw rejected(Reason.INVALID);
            }
            if (refreshTokens.markUsed(presented.hash(), now) == 0) {
                throw rejected(Reason.SUPERSEDED);
            }
            session.elevate(proof.factor(), now);
            return new Elevated(renew(presented.account(), session, now), proof);
        });
    }

    /** Session et compte du jeton présenté, ou le refus à renvoyer (les fermetures de session sont à valider). */
    private record Checked(Presented presented, SessionRejectedException rejection) {

        Presented orRejection() {
            if (rejection != null) {
                throw rejection;
            }
            return presented;
        }
    }

    private record Presented(byte[] hash, Session session, Account account) {}

    private Checked check(String rawToken, Instant now) {
        if (rawToken == null || rawToken.isBlank()) {
            return new Checked(null, rejected(Reason.MISSING));
        }
        byte[] hash = hash(rawToken);
        Optional<RefreshToken> found = refreshTokens.findById(hash);
        Optional<Session> foundSession = found.flatMap(t -> sessions.findById(t.sessionId()));
        if (foundSession.isEmpty()) {
            return new Checked(null, rejected(Reason.INVALID));
        }
        RefreshToken token = found.get();
        Session session = foundSession.get();
        if (session.isRevoked()) {
            return new Checked(null, rejected(Reason.INVALID));
        }
        if (token.usedAt() != null) {
            return new Checked(null, alreadyUsed(session, token.usedAt(), now));
        }
        if (!token.expiresAt().isAfter(now)) {
            return new Checked(null, rejected(Reason.INVALID));
        }
        Optional<Account> account = accounts.findById(session.accountId());
        if (account.isEmpty()) {
            return new Checked(null, rejected(Reason.INVALID));
        }
        if (account.get().isBeingErased()) {
            revoke(session, RevokedReason.ACCOUNT_ERASED, now);
            return new Checked(null, rejected(Reason.ACCOUNT_ERASING));
        }
        if (!account.get().isActive()) {
            revoke(session, RevokedReason.ACCOUNT_SUSPENDED, now);
            return new Checked(null, rejected(Reason.ACCOUNT_SUSPENDED));
        }
        return new Checked(new Presented(hash, session, account.get()), null);
    }

    /** Nouvelle paire de jetons pour la session présentée. */
    private Tokens renew(Account account, Session session, Instant now) {
        // Les rôles et la boutique sont relus à chaque fois : un retrait de droits vaut au plus tard à l'expiration
        // du jeton, et tout de suite s'il périme les jetons du compte (StaleTokens).
        Optional<ShopMembership> shop = currentShop(session);
        session.changeShop(shop.map(ShopMembership::shopId).orElse(null));
        session.touch(now, now.plus(properties.refreshTokenTtl()));
        return issue(account, session, shop, now, session.authTime());
    }

    /** Ferme la session du jeton, même déjà échangé. Sans effet si le jeton est inconnu. */
    @Transactional
    public void logout(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        refreshTokens
                .findById(hash(rawToken))
                .flatMap(token -> sessions.findById(token.sessionId()))
                .ifPresent(session -> revoke(session, RevokedReason.LOGOUT, clock.instant()));
    }

    /** Déconnexion de la session désignée par un jeton d'accès déjà vérifié. */
    @Transactional
    public void close(UUID sessionId) {
        sessions.findById(sessionId)
                .filter(session -> !session.isRevoked())
                .ifPresent(session -> revoke(session, RevokedReason.LOGOUT, clock.instant()));
    }

    /** Ferme toutes les autres sessions du compte, après un changement de son moyen de connexion. */
    @Transactional
    public void closeOthers(UUID accountId, UUID keptSessionId) {
        Instant now = clock.instant();
        sessions.findByAccountIdAndRevokedAtIsNull(accountId).stream()
                .filter(session -> !session.id().equals(keptSessionId))
                .forEach(session -> revoke(session, RevokedReason.PHONE_CHANGED, now));
    }

    /** Ferme toutes les sessions du compte, dont la suppression a commencé. */
    @Transactional
    public void closeAll(UUID accountId) {
        Instant now = clock.instant();
        sessions.findByAccountIdAndRevokedAtIsNull(accountId)
                .forEach(session -> revoke(session, RevokedReason.ACCOUNT_ERASED, now));
        sessions.flush();
    }

    /** Appareils connectés : les sessions encore utilisables du compte. */
    public List<Session> devices(UUID accountId) {
        return sessions.findByAccountIdAndRevokedAtIsNullAndExpiresAtAfterOrderByLastUsedAtDesc(
                accountId, clock.instant());
    }

    /**
     * Ferme un autre appareil du compte. La session courante se ferme par la déconnexion, qui efface aussi les
     * cookies.
     */
    public void closeDevice(Caller caller, UUID sessionId) {
        if (sessionId.equals(caller.sessionId())) {
            throw new DeviceRejectedException(DeviceRejectedException.Reason.CURRENT);
        }
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            Session session = sessions.findById(sessionId)
                    .filter(s -> s.accountId().equals(caller.accountId()))
                    .filter(s -> !s.isRevoked() && s.expiresAt().isAfter(now))
                    .orElseThrow(() -> new DeviceRejectedException(DeviceRejectedException.Reason.UNKNOWN));
            closeByUser(caller, session, now);
        });
        refuseAccessTokens(List.of(sessionId));
    }

    /** Ferme tous les appareils du compte sauf celui qui le demande. */
    public void closeOtherDevices(Caller caller) {
        Instant now = clock.instant();
        List<UUID> closed = transaction.execute(status -> devices(caller.accountId()).stream()
                .filter(session -> !session.id().equals(caller.sessionId()))
                .map(session -> {
                    closeByUser(caller, session, now);
                    return session.id();
                })
                .toList());
        refuseAccessTokens(closed);
    }

    private void closeByUser(Caller caller, Session session, Instant now) {
        session.revoke(RevokedReason.REVOKED_BY_USER, now);
        // Le journal désigne la session fermée ; l'adresse et le navigateur sont ceux de qui la ferme.
        securityEvents.sessionRevoked(
                new Caller(caller.accountId(), session.id(), caller.authTime(), caller.ip(), caller.userAgent()));
    }

    /** Après la validation en base : une panne de Valkey laisse seulement vivre les jetons d'accès jusqu'à leur fin. */
    private void refuseAccessTokens(List<UUID> sessionIds) {
        for (UUID sessionId : sessionIds) {
            try {
                revokedSessions.add(sessionId);
            } catch (DataAccessException e) {
                log.warn("Session {} fermée mais pas signalée à la passerelle", sessionId, e);
            }
        }
    }

    private SessionRejectedException alreadyUsed(Session session, Instant usedAt, Instant now) {
        if (usedAt.plus(properties.reuseGrace()).isAfter(now)) {
            return rejected(Reason.SUPERSEDED);
        }
        revoke(session, RevokedReason.REUSE_DETECTED, now);
        log.warn(
                "Jeton de rafraîchissement réutilisé : session {} du compte {} fermée",
                session.id(),
                session.accountId());
        return rejected(Reason.REUSED);
    }

    /**
     * Ferme la session en base (plus de renouvellement) et dans Valkey (ses jetons d'accès encore valables sont
     * refusés par la passerelle).
     */
    private void revoke(Session session, RevokedReason reason, Instant now) {
        session.revoke(reason, now);
        revokedSessions.add(session.id());
    }

    private Tokens issue(
            Account account, Session session, Optional<ShopMembership> shop, Instant now, Instant authTime) {
        String refreshToken = newToken();
        Instant refreshExpiresAt = now.plus(properties.refreshTokenTtl());
        refreshTokens.save(new RefreshToken(hash(refreshToken), session.id(), refreshExpiresAt));
        // Second facteur actif sur le compte mais pas saisi dans cette session, ou session de vitrine : droits de
        // simple acheteur seulement.
        boolean secondFactorPending = !session.hasMfa() && mfa.isEnabled(account.id());
        boolean restricted = secondFactorPending || session.scope() == Scope.STOREFRONT;
        List<String> amr = session.amr();
        AccessToken accessToken =
                accessTokens.issue(account, session.id(), shop, authTime, amr, restricted, secondFactorPending);
        return new Tokens(account.id(), accessToken, refreshToken, refreshExpiresAt);
    }

    /** La boutique de la session si le compte en est toujours membre, sinon la boutique par défaut. */
    private Optional<ShopMembership> currentShop(Session session) {
        if (session.scope() == Scope.STOREFRONT) {
            return Optional.empty();
        }
        return session.shopId()
                .flatMap(shopId -> memberships.lockByAccountId(session.accountId()).stream()
                        .filter(m -> m.shopId().equals(shopId))
                        .findFirst())
                .or(() -> defaultShop(session.accountId()));
    }

    /** Boutique dont le compte est propriétaire, sinon la plus ancienne où il travaille. */
    private Optional<ShopMembership> defaultShop(UUID accountId) {
        return memberships.lockByAccountId(accountId).stream()
                .min(Comparator.comparing((ShopMembership m) -> m.role() != Role.SHOP_OWNER)
                        .thenComparing(ShopMembership::createdAt));
    }

    private String newToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        return TOKEN_ENCODING.encodeToString(bytes);
    }

    /**
     * SHA-256 suffit ici, contrairement aux codes SMS : un jeton de 256 bits aléatoires ne se devine pas en essayant
     * toutes les valeurs.
     */
    static byte[] hash(String rawToken) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String truncate(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return null;
        }
        return userAgent.length() <= USER_AGENT_MAX_LENGTH ? userAgent : userAgent.substring(0, USER_AGENT_MAX_LENGTH);
    }

    private static SessionRejectedException rejected(Reason reason) {
        return new SessionRejectedException(reason);
    }
}
