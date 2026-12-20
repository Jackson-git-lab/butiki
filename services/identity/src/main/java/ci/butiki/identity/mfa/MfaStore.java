package ci.butiki.identity.mfa;

import ci.butiki.identity.mfa.SecretCipher.Sealed;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Accès SQL aux secrets TOTP et aux codes de secours. Chaque règle de concurrence est une seule requête
 * conditionnelle : le nombre de lignes modifiées dit qui a gagné, sans verrou tenu pendant le calcul d'un code.
 */
@Component
class MfaStore {

    /** Ligne de {@code totp_credentials} ; {@code live} : l'activation en cours n'a pas expiré (heure de la base). */
    record Credentials(UUID accountId, Sealed secret, Instant confirmedAt, boolean live) {

        boolean confirmed() {
            return confirmedAt != null;
        }

        @Override
        public String toString() {
            return "Credentials[confirmed=" + confirmed() + "]";
        }
    }

    private final JdbcTemplate jdbc;

    MfaStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Credentials> find(UUID accountId) {
        return jdbc.query("""
                        SELECT account_id, secret_ciphertext, key_version, confirmed_at,
                               setup_expires_at > now() AS live
                          FROM identity.totp_credentials WHERE account_id = ?
                        """, MfaStore::credentials, accountId).stream().findFirst();
    }

    /**
     * Commence (ou recommence) l'activation. Sans effet, et {@code false}, si la validation en deux étapes est déjà
     * active : un secret confirmé ne se remplace jamais par cette voie.
     */
    boolean startSetup(UUID accountId, Sealed secret, Duration ttl) {
        return jdbc.update("""
                        INSERT INTO identity.totp_credentials
                            (account_id, secret_ciphertext, key_version, setup_expires_at)
                        VALUES (?, ?, ?, now() + make_interval(secs => ?))
                        ON CONFLICT (account_id) DO UPDATE
                           SET secret_ciphertext = EXCLUDED.secret_ciphertext,
                               key_version = EXCLUDED.key_version,
                               setup_expires_at = EXCLUDED.setup_expires_at,
                               last_used_step = 0
                         WHERE identity.totp_credentials.confirmed_at IS NULL
                        """, accountId, secret.data(), secret.keyVersion(), ttl.toSeconds()) == 1;
    }

    /** Active, une seule fois : un double clic ou deux appareils n'obtiennent qu'un {@code true}. */
    boolean confirm(UUID accountId, long step) {
        return jdbc.update("""
                        UPDATE identity.totp_credentials
                           SET confirmed_at = now(), setup_expires_at = NULL, last_used_step = ?
                         WHERE account_id = ? AND confirmed_at IS NULL AND setup_expires_at > now()
                        """, step, accountId) == 1;
    }

    /** Retient le pas utilisé ; {@code false} si ce pas (ou un plus récent) a déjà servi : code rejoué. */
    boolean advanceStep(UUID accountId, long step) {
        return jdbc.update("""
                        UPDATE identity.totp_credentials SET last_used_step = ?
                         WHERE account_id = ? AND last_used_step < ? AND confirmed_at IS NOT NULL
                        """, step, accountId, step) == 1;
    }

    void delete(UUID accountId) {
        jdbc.update("DELETE FROM identity.totp_credentials WHERE account_id = ?", accountId);
        jdbc.update("DELETE FROM identity.recovery_codes WHERE account_id = ?", accountId);
    }

    /** Les sessions du compte ne comptent plus comme validées par un second facteur (validation désactivée). */
    void forgetSecondFactorInSessions(UUID accountId) {
        jdbc.update("""
                UPDATE identity.sessions
                   SET amr = array_remove(array_remove(array_remove(amr, 'mfa'), 'otp'), 'recovery')
                 WHERE account_id = ?
                """, accountId);
    }

    /** Remplace tout le lot : les anciens codes sont effacés dans la même transaction que l'ajout des nouveaux. */
    void replaceRecoveryCodes(UUID accountId, List<byte[]> hashes) {
        jdbc.update("DELETE FROM identity.recovery_codes WHERE account_id = ?", accountId);
        for (byte[] hash : hashes) {
            jdbc.update("INSERT INTO identity.recovery_codes (account_id, code_hash) VALUES (?, ?)", accountId, hash);
        }
    }

    /** Usage unique : exactement une ligne modifiée, sinon le code est faux ou déjà utilisé. */
    boolean consumeRecoveryCode(UUID accountId, byte[] hash) {
        return jdbc.update("""
                        UPDATE identity.recovery_codes SET used_at = now()
                         WHERE account_id = ? AND code_hash = ? AND used_at IS NULL
                        """, accountId, hash) == 1;
    }

    int remainingRecoveryCodes(UUID accountId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM identity.recovery_codes WHERE account_id = ? AND used_at IS NULL",
                Integer.class,
                accountId);
        return count == null ? 0 : count;
    }

    /** Secrets chiffrés avec une autre clé que la clé active, par lots. */
    List<Credentials> withOtherKeyVersion(int activeVersion, int limit) {
        return jdbc.query("""
                SELECT account_id, secret_ciphertext, key_version, confirmed_at, setup_expires_at > now() AS live
                  FROM identity.totp_credentials WHERE key_version <> ? LIMIT ?
                """, MfaStore::credentials, activeVersion, limit);
    }

    /** Remplace le secret chiffré si personne ne l'a changé entre-temps (même version de clé qu'à la lecture). */
    boolean replaceSecret(UUID accountId, int previousVersion, Sealed secret) {
        return jdbc.update("""
                        UPDATE identity.totp_credentials SET secret_ciphertext = ?, key_version = ?
                         WHERE account_id = ? AND key_version = ?
                        """, secret.data(), secret.keyVersion(), accountId, previousVersion) == 1;
    }

    private static Credentials credentials(ResultSet rs, int row) throws SQLException {
        OffsetDateTime confirmed = rs.getObject("confirmed_at", OffsetDateTime.class);
        return new Credentials(
                rs.getObject("account_id", UUID.class),
                new Sealed(rs.getBytes("secret_ciphertext"), rs.getInt("key_version")),
                confirmed == null ? null : confirmed.toInstant(),
                rs.getBoolean("live"));
    }
}
