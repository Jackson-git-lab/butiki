package ci.butiki.identity.mfa;

import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.mfa.MfaNotices.Kind;
import ci.butiki.identity.mfa.MfaRejectedException.Reason;
import ci.butiki.identity.mfa.MfaStore.Credentials;
import ci.butiki.identity.mfa.SecurityEvents.Type;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Validation en deux étapes par application d'authentification (TOTP). Activation en deux temps : {@link #setup}
 * montre le secret, {@link #confirm} prouve que l'application l'a bien enregistré et livre les codes de secours.
 *
 * <p>Toute opération qui change l'état exige une connexion récente. Chaque code faux, TOTP ou de secours, compte
 * dans le même blocage progressif ({@link Lockouts}). Un code TOTP ne sert qu'une fois : le pas utilisé est retenu
 * en base par une mise à jour conditionnelle, donc deux requêtes simultanées avec le même code ne passent pas toutes
 * les deux.
 */
@Service
public class MfaService {

    /** Activation commencée : le secret n'est montré qu'ici, jamais relu ensuite. */
    public record Setup(String secret, String otpauthUri, long expiresInSeconds) {

        @Override
        public String toString() {
            return "Setup[expiresInSeconds=" + expiresInSeconds + "]";
        }
    }

    /** Codes de secours en clair, montrés une seule fois. */
    public record RecoveryCodeBatch(List<String> codes) {

        @Override
        public String toString() {
            return "RecoveryCodeBatch[count=" + codes.size() + "]";
        }
    }

    /**
     * Second facteur accepté : {@code factor} est la valeur d'{@code amr} correspondante ({@code otp} ou
     * {@code recovery}).
     */
    public record Verification(String factor, int recoveryCodesRemaining) {}

    public record Status(boolean enabled, Instant confirmedAt, int recoveryCodesRemaining) {}

    private final MfaProperties properties;
    private final MfaStore store;
    private final SecretCipher cipher;
    private final RecoveryCodes recoveryCodes;
    private final Lockouts lockouts;
    private final SecurityEvents events;
    private final MfaNotices notices;
    private final AccountRepository accounts;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    MfaService(
            MfaProperties properties,
            MfaStore store,
            SecretCipher cipher,
            RecoveryCodes recoveryCodes,
            Lockouts lockouts,
            SecurityEvents events,
            MfaNotices notices,
            AccountRepository accounts,
            TransactionTemplate transaction,
            Clock clock) {
        this.properties = properties;
        this.store = store;
        this.cipher = cipher;
        this.recoveryCodes = recoveryCodes;
        this.lockouts = lockouts;
        this.events = events;
        this.notices = notices;
        this.accounts = accounts;
        this.transaction = transaction;
        this.clock = clock;
    }

    public Status status(UUID accountId) {
        return store.find(accountId)
                .filter(Credentials::confirmed)
                .map(c -> new Status(true, c.confirmedAt(), store.remainingRecoveryCodes(accountId)))
                .orElse(new Status(false, null, 0));
    }

    public boolean isEnabled(UUID accountId) {
        return store.find(accountId).filter(Credentials::confirmed).isPresent();
    }

    /**
     * Refuse une opération de sécurité à une session qui n'a pas saisi le second facteur de son compte (403
     * {@code mfa.required}). Un compte sans validation active n'est pas concerné.
     */
    public void requireVerified(UUID accountId, Collection<String> amr) {
        if ((amr == null || !amr.contains("mfa")) && isEnabled(accountId)) {
            throw MfaRejectedException.of(Reason.MFA_REQUIRED);
        }
    }

    /**
     * Second facteur d'une connexion (ou d'une réauthentification si {@code stepUp}) : un code de l'application ou,
     * à défaut, un code de secours. Les essais comptent dans le blocage progressif ; un code ne sert qu'une fois.
     */
    public Verification verify(Caller caller, String code, String recoveryCode, boolean stepUp) {
        UUID id = caller.accountId();
        boolean withRecovery = recoveryCode != null && !recoveryCode.isBlank();
        boolean withCode = code != null && !code.isBlank();
        if (withRecovery == withCode) {
            throw MfaRejectedException.invalidCode(0);
        }
        lockouts.requireOpen(id);
        Credentials credentials = requireEnabled(id);
        BooleanSupplier proof = proof(caller, credentials, code, recoveryCode, withRecovery);
        boolean done = Boolean.TRUE.equals(transaction.execute(status -> {
            if (!proof.getAsBoolean()) {
                return false;
            }
            events.record(stepUp ? Type.STEP_UP : Type.MFA_VERIFIED, caller);
            return true;
        }));
        if (!done) {
            throw failed(caller);
        }
        lockouts.clearAttempts(id);
        if (withRecovery) {
            notices.send(id, Kind.RECOVERY_CODE_USED);
        }
        return new Verification(withRecovery ? "recovery" : "otp", store.remainingRecoveryCodes(id));
    }

    /** Nouveau secret ; remplace celui d'une activation commencée et jamais confirmée. */
    public Setup setup(Caller caller) {
        requireRecentLogin(caller);
        Account account = accounts.findById(caller.accountId()).orElseThrow();
        byte[] secret = new byte[Totp.SECRET_BYTES];
        random.nextBytes(secret);
        if (!store.startSetup(caller.accountId(), cipher.encrypt(secret, caller.accountId()), properties.setupTtl())) {
            throw MfaRejectedException.of(Reason.ALREADY_ENABLED);
        }
        String label = account.email().or(account::phone).orElse(account.id().toString());
        return new Setup(
                Base32.encode(secret),
                Totp.otpauthUri(properties.issuer(), label, secret),
                properties.setupTtl().toSeconds());
    }

    /** Active si le code est juste ; renvoie les codes de secours, une seule fois. */
    public RecoveryCodeBatch confirm(Caller caller, String code) {
        requireRecentLogin(caller);
        UUID id = caller.accountId();
        lockouts.requireOpen(id);
        Credentials credentials = store.find(id).orElseThrow(() -> MfaRejectedException.of(Reason.SETUP_EXPIRED));
        if (credentials.confirmed()) {
            throw MfaRejectedException.of(Reason.ALREADY_ENABLED);
        }
        if (!credentials.live()) {
            throw MfaRejectedException.of(Reason.SETUP_EXPIRED);
        }
        OptionalLong step = Totp.verify(cipher.decrypt(credentials.secret(), id), code, clock.instant());
        if (step.isEmpty()) {
            throw failed(caller);
        }
        RecoveryCodeBatch batch = transaction.execute(status -> {
            if (!store.confirm(id, step.getAsLong())) {
                // Perdu contre une autre confirmation, ou expiré entre la lecture et l'écriture.
                boolean already = store.find(id).filter(Credentials::confirmed).isPresent();
                throw MfaRejectedException.of(already ? Reason.ALREADY_ENABLED : Reason.SETUP_EXPIRED);
            }
            List<String> codes = recoveryCodes.generate();
            store.replaceRecoveryCodes(id, hashes(id, codes));
            events.record(Type.MFA_ENABLED, caller);
            return new RecoveryCodeBatch(codes);
        });
        lockouts.clearAttempts(id);
        notices.send(id, Kind.ENABLED);
        return batch;
    }

    /** Remplace les codes de secours ; les anciens sont effacés dans la même transaction. */
    public RecoveryCodeBatch regenerateRecoveryCodes(Caller caller, String code) {
        requireRecentLogin(caller);
        UUID id = caller.accountId();
        lockouts.requireOpen(id);
        Credentials credentials = requireEnabled(id);
        OptionalLong step = Totp.verify(cipher.decrypt(credentials.secret(), id), code, clock.instant());
        if (step.isEmpty()) {
            throw failed(caller);
        }
        Optional<RecoveryCodeBatch> batch = Optional.ofNullable(transaction.execute(status -> {
            if (!store.advanceStep(id, step.getAsLong())) {
                return null;
            }
            List<String> codes = recoveryCodes.generate();
            store.replaceRecoveryCodes(id, hashes(id, codes));
            events.record(Type.RECOVERY_CODES_REGENERATED, caller);
            return new RecoveryCodeBatch(codes);
        }));
        // Pas rejoué : code déjà utilisé, ou validation désactivée entre-temps.
        RecoveryCodeBatch result = batch.orElseThrow(() -> failed(caller));
        lockouts.clearAttempts(id);
        return result;
    }

    /** Désactive avec un code TOTP ou, si le téléphone est perdu, avec un code de secours. */
    public void disable(Caller caller, String code, String recoveryCode) {
        requireRecentLogin(caller);
        UUID id = caller.accountId();
        boolean withRecovery = recoveryCode != null && !recoveryCode.isBlank();
        boolean withCode = code != null && !code.isBlank();
        if (withRecovery == withCode) {
            // Ni l'un ni l'autre, ou les deux : demande mal formée, pas un essai.
            throw MfaRejectedException.invalidCode(0);
        }
        lockouts.requireOpen(id);
        Credentials credentials = requireEnabled(id);

        BooleanSupplier proof = proof(caller, credentials, code, recoveryCode, withRecovery);
        boolean done = Boolean.TRUE.equals(transaction.execute(status -> {
            if (!proof.getAsBoolean()) {
                return false;
            }
            store.delete(id);
            store.forgetSecondFactorInSessions(id);
            events.record(Type.MFA_DISABLED, caller);
            return true;
        }));
        if (!done) {
            throw failed(caller);
        }
        lockouts.clearAttempts(id);
        if (withRecovery) {
            notices.send(id, Kind.RECOVERY_CODE_USED);
        }
        notices.send(id, Kind.DISABLED);
    }

    /**
     * La preuve à exécuter dans la transaction qui décide : pas de code TOTP déjà utilisé, ou un code de secours
     * encore valable (consommé du même coup). Un code illisible compte comme un essai raté.
     */
    private BooleanSupplier proof(
            Caller caller, Credentials credentials, String code, String recoveryCode, boolean withRecovery) {
        UUID id = caller.accountId();
        if (withRecovery) {
            String normalized = RecoveryCodes.normalize(recoveryCode);
            if (normalized.isEmpty()) {
                throw failed(caller);
            }
            return () -> {
                if (!store.consumeRecoveryCode(id, recoveryCodes.hash(id, normalized))) {
                    return false;
                }
                events.record(Type.RECOVERY_CODE_USED, caller);
                return true;
            };
        }
        OptionalLong step = Totp.verify(cipher.decrypt(credentials.secret(), id), code, clock.instant());
        if (step.isEmpty()) {
            throw failed(caller);
        }
        return () -> store.advanceStep(id, step.getAsLong());
    }

    private Credentials requireEnabled(UUID accountId) {
        return store.find(accountId)
                .filter(Credentials::confirmed)
                .orElseThrow(() -> MfaRejectedException.of(Reason.NOT_ENABLED));
    }

    private void requireRecentLogin(Caller caller) {
        Instant authTime = caller.authTime();
        if (authTime == null || authTime.isBefore(clock.instant().minus(properties.recentLogin()))) {
            throw MfaRejectedException.of(Reason.REAUTHENTICATION_REQUIRED);
        }
    }

    /** Compte le code faux, journalise, et produit le refus : essais restants, ou blocage s'il vient de tomber. */
    private MfaRejectedException failed(Caller caller) {
        Lockouts.Failure failure = lockouts.recordFailure(caller.accountId());
        transaction.executeWithoutResult(status -> {
            events.record(Type.MFA_FAILED, caller);
            if (failure.locked()) {
                events.record(Type.MFA_LOCKED, caller);
            }
        });
        if (failure.locked()) {
            notices.send(caller.accountId(), Kind.LOCKED);
            return MfaRejectedException.locked(failure.lockedFor());
        }
        return MfaRejectedException.invalidCode(failure.remainingAttempts());
    }

    private List<byte[]> hashes(UUID accountId, List<String> codes) {
        return codes.stream()
                .map(c -> recoveryCodes.hash(accountId, RecoveryCodes.normalize(c)))
                .toList();
    }
}
