package ci.butiki.identity.admin;

import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.account.AccountStatus;
import ci.butiki.identity.account.Emails;
import ci.butiki.identity.account.Role;
import ci.butiki.identity.admin.AdminRejectedException.Reason;
import ci.butiki.identity.mfa.RecoveryCodes;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recherche d'un compte par son adresse e-mail exacte, pour gérer l'équipe. Ni liste, ni début d'adresse : on ne
 * parcourt pas les comptes. Chaque recherche est journalisée, trouvée ou non, et leur nombre est borné.
 */
@Service
public class AccountSearches {

    static final int PER_HOUR = 20;
    static final Duration WINDOW = Duration.ofHours(1);

    /** Le compte trouvé : ce qu'il faut pour décider d'un rôle, rien de plus. */
    public record Found(UUID id, String email, String displayName, AccountStatus status, Optional<Role> role) {}

    private final AccountRepository accounts;
    private final RecoveryCodes codes;
    private final JdbcTemplate jdbc;
    private final StringRedisTemplate redis;

    AccountSearches(AccountRepository accounts, RecoveryCodes codes, JdbcTemplate jdbc, StringRedisTemplate redis) {
        this.accounts = accounts;
        this.codes = codes;
        this.jdbc = jdbc;
        this.redis = redis;
    }

    @Transactional
    public Optional<Found> byEmail(UUID actorId, String email, String ip) {
        String wanted;
        try {
            wanted = Emails.normalize(email);
        } catch (IllegalArgumentException e) {
            throw new AdminRejectedException(Reason.INVALID_EMAIL);
        }
        count(actorId);
        Optional<Account> account = accounts.findByEmail(wanted);
        jdbc.update(
                "insert into identity.account_searches (id, actor_id, email_hash, account_id, ip_hash)"
                        + " values (?, ?, ?, ?, ?)",
                UUID.randomUUID(),
                actorId,
                codes.emailSearchHash(wanted),
                account.map(Account::id).orElse(null),
                ip == null ? null : codes.ipHash(ip));
        return account.map(a -> new Found(a.id(), wanted, a.displayName().orElse(null), a.status(), a.platformRole()));
    }

    private void count(UUID actorId) {
        String key = "admin:account-search:" + actorId;
        redis.opsForValue().setIfAbsent(key, "0", WINDOW);
        Long used = redis.opsForValue().increment(key);
        if (used == null || used > PER_HOUR) {
            Long seconds = redis.getExpire(key);
            throw new AdminRejectedException(
                    Reason.SEARCH_LIMIT, seconds == null || seconds <= 0 ? WINDOW : Duration.ofSeconds(seconds));
        }
    }
}
