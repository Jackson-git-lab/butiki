package ci.butiki.identity.mfa;

import io.micrometer.core.instrument.MeterRegistry;
import java.security.SecureRandom;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Journal de sécurité : une ligne par changement d'état, écrite dans la transaction qui le décide (si la transaction
 * échoue, la ligne disparaît avec lui). Le compteur Micrometer n'avance qu'une fois la transaction validée.
 */
@Component
public class SecurityEvents {

    enum Type {
        MFA_ENABLED,
        MFA_DISABLED,
        MFA_RESET_BY_SUPPORT,
        MFA_VERIFIED,
        MFA_FAILED,
        MFA_LOCKED,
        RECOVERY_CODE_USED,
        RECOVERY_CODES_REGENERATED,
        STEP_UP,
        SESSION_REVOKED
    }

    private static final int MAX_USER_AGENT = 256;

    private final JdbcTemplate jdbc;
    private final RecoveryCodes codes;
    private final MeterRegistry meters;
    private final SecureRandom random = new SecureRandom();
    private final AtomicLong last = new AtomicLong();

    SecurityEvents(JdbcTemplate jdbc, RecoveryCodes codes, MeterRegistry meters) {
        this.jdbc = jdbc;
        this.codes = codes;
        this.meters = meters;
    }

    /** Appareil déconnecté par son titulaire ; {@code caller.sessionId()} désigne la session fermée. */
    public void sessionRevoked(Caller caller) {
        record(Type.SESSION_REVOKED, caller);
    }

    void record(Type type, Caller caller) {
        String userAgent = caller.userAgent();
        if (userAgent != null && userAgent.length() > MAX_USER_AGENT) {
            userAgent = userAgent.substring(0, MAX_USER_AGENT);
        }
        jdbc.update(
                """
                INSERT INTO identity.security_events (id, account_id, session_id, type, ip_hash, user_agent)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                newId(),
                caller.accountId(),
                caller.sessionId(),
                type.name(),
                caller.ip() == null ? null : codes.ipHash(caller.ip()),
                userAgent);
        Runnable count =
                () -> meters.counter("identity.mfa.events", "type", type.name()).increment();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    count.run();
                }
            });
        } else {
            count.run();
        }
    }

    /**
     * UUID v7 : 48 bits d'horloge puis un compteur (les lignes écrites dans la même milliseconde restent dans l'ordre)
     * et du hasard.
     */
    private UUID newId() {
        long next = last.updateAndGet(previous -> Math.max(previous + 1, System.currentTimeMillis() << 12));
        long high = ((next >> 12) << 16) | 0x7000L | (next & 0x0FFFL);
        long low = (random.nextLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
        return new UUID(high, low);
    }
}
