package ci.butiki.identity.otp;

import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.account.PhoneNumbers;
import ci.butiki.identity.otp.OtpRejectedException.Reason;
import ci.butiki.identity.sms.SmsSender;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Connexion et inscription par code SMS : le même parcours sert aux deux, le compte est créé à la première
 * vérification réussie.
 *
 * <p>La réponse à une demande de code est la même que le numéro ait un compte ou non : on ne peut pas s'en servir
 * pour savoir qui est inscrit.
 */
@Service
public class OtpService {

    /** Envoi accepté : durée de vie du code et délai avant de pouvoir en redemander un. */
    public record OtpSent(Duration expiresIn, Duration resendIn) {}

    /** Connexion réussie. */
    public record OtpVerified(UUID accountId, boolean newAccount) {}

    private final OtpProperties properties;
    private final OtpStore store;
    private final OtpHasher hasher;
    private final SmsSender sms;
    private final AccountRepository accounts;
    private final TransactionTemplate transaction;
    private final Clock clock;

    OtpService(
            OtpProperties properties,
            OtpStore store,
            OtpHasher hasher,
            SmsSender sms,
            AccountRepository accounts,
            TransactionTemplate transaction,
            Clock clock) {
        this.properties = properties;
        this.store = store;
        this.hasher = hasher;
        this.sms = sms;
        this.accounts = accounts;
        this.transaction = transaction;
        this.clock = clock;
    }

    public OtpSent requestCode(String rawPhone, String clientIp, Locale locale) {
        String phone = normalize(rawPhone);
        String phoneKey = hasher.phoneKey(phone);

        rejectIfLocked(phoneKey);
        // L'adresse IP d'abord : un robot qui essaie des milliers de numéros est arrêté avant le premier SMS.
        if (store.increment(OtpStore.key("sends", "ip:" + clientIp), properties.window())
                > properties.maxSendsPerIp()) {
            throw tooMany(OtpStore.key("sends", "ip:" + clientIp));
        }
        if (!store.startResendDelay(phoneKey, properties.resendDelay())) {
            throw OtpRejectedException.retryAfter(
                    Reason.RESEND_TOO_SOON, remainingOr(OtpStore.key("resend", phoneKey), properties.resendDelay()));
        }
        if (store.increment(OtpStore.key("sends", phoneKey), properties.window()) > properties.maxSendsPerPhone()) {
            throw tooMany(OtpStore.key("sends", phoneKey));
        }

        String code = hasher.newCode();
        store.saveCode(phoneKey, hasher.codeHash(phone, code), properties.codeTtl());
        sms.send(phone, OtpMessages.sms(code, properties.codeTtl(), locale));
        return new OtpSent(properties.codeTtl(), properties.resendDelay());
    }

    public OtpVerified verifyCode(String rawPhone, String code, String clientIp) {
        String phone = normalize(rawPhone);
        String phoneKey = hasher.phoneKey(phone);

        if (store.increment(OtpStore.key("verifications", "ip:" + clientIp), properties.window())
                > properties.maxVerificationsPerIp()) {
            throw tooMany(OtpStore.key("verifications", "ip:" + clientIp));
        }
        rejectIfLocked(phoneKey);

        String expected = store.code(phoneKey);
        if (expected == null) {
            throw OtpRejectedException.of(Reason.EXPIRED);
        }
        if (!OtpHasher.matches(expected, hasher.codeHash(phone, code))) {
            long attempts = store.increment(OtpStore.key("attempts", phoneKey), properties.lockDuration());
            if (attempts >= properties.maxAttempts()) {
                store.lock(phoneKey, properties.lockDuration());
                throw OtpRejectedException.retryAfter(Reason.LOCKED, properties.lockDuration());
            }
            throw OtpRejectedException.invalidCode((int) (properties.maxAttempts() - attempts));
        }
        // Deux vérifications simultanées du même bon code : une seule passe.
        if (!store.consumeCode(phoneKey)) {
            throw OtpRejectedException.of(Reason.EXPIRED);
        }
        store.clearAttempts(phoneKey);
        return transaction.execute(status -> signIn(phone));
    }

    private OtpVerified signIn(String phone) {
        var existing = accounts.findByPhone(phone);
        Account account = existing.orElseGet(() -> Account.withPhone(phone));
        if (!account.isActive()) {
            throw OtpRejectedException.of(Reason.ACCOUNT_SUSPENDED);
        }
        account.markPhoneVerified(clock.instant());
        Account saved = accounts.save(account);
        return new OtpVerified(saved.id(), existing.isEmpty());
    }

    private static String normalize(String rawPhone) {
        try {
            return PhoneNumbers.normalize(rawPhone);
        } catch (IllegalArgumentException e) {
            throw OtpRejectedException.of(Reason.INVALID_PHONE);
        }
    }

    private void rejectIfLocked(String phoneKey) {
        Duration locked = store.remaining(OtpStore.key("lock", phoneKey));
        if (locked != null) {
            throw OtpRejectedException.retryAfter(Reason.LOCKED, locked);
        }
    }

    private OtpRejectedException tooMany(String counterKey) {
        return OtpRejectedException.retryAfter(Reason.TOO_MANY_REQUESTS, remainingOr(counterKey, properties.window()));
    }

    private Duration remainingOr(String key, Duration fallback) {
        Duration remaining = store.remaining(key);
        return remaining == null ? fallback : remaining;
    }
}
