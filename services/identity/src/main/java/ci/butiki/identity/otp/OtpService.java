package ci.butiki.identity.otp;

import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.account.DisposableEmailDomains;
import ci.butiki.identity.account.Emails;
import ci.butiki.identity.account.PhoneNumbers;
import ci.butiki.identity.mail.MailSender;
import ci.butiki.identity.otp.OtpRejectedException.Reason;
import ci.butiki.identity.session.SessionService;
import ci.butiki.identity.sms.SmsSender;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Connexion et inscription par code à usage unique, reçu par SMS ou par e-mail : pas de mot de passe. Le même
 * parcours sert aux deux, le compte est créé à la première vérification réussie.
 *
 * <p>La réponse à une demande de code est la même que le numéro ou l'adresse ait un compte ou non : on ne peut pas
 * s'en servir pour savoir qui est inscrit.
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
    private final MailSender mail;
    private final DisposableEmailDomains disposableDomains;
    private final AccountRepository accounts;
    private final SessionService sessions;
    private final PhoneChangeNotices phoneNotices;
    private final TransactionTemplate transaction;
    private final Clock clock;

    OtpService(
            OtpProperties properties,
            OtpStore store,
            OtpHasher hasher,
            SmsSender sms,
            MailSender mail,
            DisposableEmailDomains disposableDomains,
            AccountRepository accounts,
            SessionService sessions,
            PhoneChangeNotices phoneNotices,
            TransactionTemplate transaction,
            Clock clock) {
        this.properties = properties;
        this.store = store;
        this.hasher = hasher;
        this.sms = sms;
        this.mail = mail;
        this.disposableDomains = disposableDomains;
        this.accounts = accounts;
        this.sessions = sessions;
        this.phoneNotices = phoneNotices;
        this.transaction = transaction;
        this.clock = clock;
    }

    public OtpSent requestCode(Channel channel, String rawAddress, String clientIp, Locale locale) {
        if (channel == Channel.SMS) {
            requireSms();
        }
        String address = normalize(channel, rawAddress);
        String addressKey = hasher.addressKey(channel, address);

        rejectIfLocked(addressKey);
        // L'adresse IP d'abord : un robot qui essaie des milliers de numéros est arrêté avant le premier envoi.
        if (store.increment(OtpStore.key("sends", "ip:" + clientIp), properties.window())
                > properties.maxSendsPerIp()) {
            throw tooMany(OtpStore.key("sends", "ip:" + clientIp));
        }
        if (!store.startResendDelay(addressKey, properties.resendDelay())) {
            throw OtpRejectedException.retryAfter(
                    Reason.RESEND_TOO_SOON, remainingOr(OtpStore.key("resend", addressKey), properties.resendDelay()));
        }
        if (store.increment(OtpStore.key("sends", addressKey), properties.window()) > properties.maxSendsPerAddress()) {
            throw tooMany(OtpStore.key("sends", addressKey));
        }

        String code = hasher.newCode();
        store.saveCode(addressKey, hasher.codeHash(address, code), properties.codeTtl());
        switch (channel) {
            case SMS -> sms.send(address, OtpMessages.sms(code, properties.codeTtl(), locale));
            case EMAIL -> {
                var message = OtpMessages.email(code, properties.codeTtl(), locale);
                mail.send(address, message.subject(), message.text());
            }
        }
        return new OtpSent(properties.codeTtl(), properties.resendDelay());
    }

    public OtpVerified verifyCode(Channel channel, String rawAddress, String code, String clientIp) {
        String address = checkCode(channel, rawAddress, code, clientIp);
        return transaction.execute(status -> signIn(channel, address));
    }

    /**
     * Ajoute ou remplace le numéro d'un compte. Le code a été demandé par {@link #requestCode} ; un numéro déjà lié à
     * un autre compte est refusé, mais seulement après le bon code : on ne peut pas s'en servir pour savoir quels
     * numéros sont inscrits. Si le numéro change, les autres sessions du compte sont fermées et le titulaire est
     * prévenu à son ancien numéro et par e-mail.
     *
     * @param currentSessionId la session qui fait la demande, seule à rester ouverte
     */
    public void verifyPhoneForAccount(
            UUID accountId, UUID currentSessionId, String rawPhone, String code, String clientIp) {
        String phone = checkCode(Channel.SMS, rawPhone, code, clientIp);
        PhoneChange change = transaction.execute(status -> {
            accounts.findByPhone(phone)
                    .filter(other -> !other.id().equals(accountId))
                    .ifPresent(other -> {
                        throw OtpRejectedException.of(Reason.PHONE_TAKEN);
                    });
            Account account = accounts.findById(accountId).orElseThrow();
            String previous = account.phone().orElse(null);
            account.changePhone(phone);
            account.markPhoneVerified(clock.instant());
            accounts.save(account);
            if (Objects.equals(previous, phone)) {
                return null;
            }
            sessions.closeOthers(accountId, currentSessionId);
            return new PhoneChange(previous, account.email().orElse(null), account.locale());
        });
        // Après la validation : on n'annonce pas un changement qui a été annulé.
        if (change != null) {
            phoneNotices.send(change.previousPhone(), change.email(), phone, change.locale());
        }
    }

    private record PhoneChange(String previousPhone, String email, String locale) {}

    /**
     * Code qui prouve qu'un numéro Wave est bien entre les mains du commerçant avant d'y envoyer l'argent d'une
     * boutique. Usage dédié : ses clés sont propres à la boutique, un code de connexion n'y vaut rien et
     * inversement. Les envois restent comptés par numéro avec ceux de la connexion, et par compte.
     */
    public OtpSent requestPayoutNumberCode(UUID shopId, UUID accountId, String rawPhone, Locale locale) {
        requireSms();
        String phone = normalize(Channel.SMS, rawPhone);
        String numberKey = hasher.addressKey(Channel.SMS, phone);
        String key = payoutKey(shopId, numberKey);

        rejectIfLocked(key);
        String accountSends = OtpStore.key("sends", "account:" + accountId);
        if (store.increment(accountSends, properties.window()) > properties.maxSendsPerAddress()) {
            throw tooMany(accountSends);
        }
        if (!store.startResendDelay(key, properties.resendDelay())) {
            throw OtpRejectedException.retryAfter(
                    Reason.RESEND_TOO_SOON, remainingOr(OtpStore.key("resend", key), properties.resendDelay()));
        }
        if (store.increment(OtpStore.key("sends", numberKey), properties.window()) > properties.maxSendsPerAddress()) {
            throw tooMany(OtpStore.key("sends", numberKey));
        }

        String code = hasher.newCode();
        store.saveCode(key, hasher.codeHash(phone, code), properties.codeTtl());
        sms.send(phone, OtpMessages.payoutNumberSms(code, properties.codeTtl(), locale));
        return new OtpSent(properties.codeTtl(), properties.resendDelay());
    }

    /** Contrôle et consomme le code demandé par {@link #requestPayoutNumberCode}. */
    public void verifyPayoutNumberCode(UUID shopId, UUID accountId, String rawPhone, String code) {
        String phone = normalize(Channel.SMS, rawPhone);
        String checks = OtpStore.key("verifications", "account:" + accountId);
        if (store.increment(checks, properties.window()) > properties.maxVerificationsPerIp()) {
            throw tooMany(checks);
        }
        consume(payoutKey(shopId, hasher.addressKey(Channel.SMS, phone)), phone, code);
    }

    /** Les codes par SMS ne sont possibles qu'avec un fournisseur. */
    public boolean smsAvailable() {
        return sms.available();
    }

    private void requireSms() {
        if (!sms.available()) {
            throw OtpRejectedException.of(Reason.SMS_UNAVAILABLE);
        }
    }

    private static String payoutKey(UUID shopId, String numberKey) {
        return "payout:" + shopId + ":" + numberKey;
    }

    /** Contrôle le code et le consomme ; renvoie l'adresse normalisée. */
    private String checkCode(Channel channel, String rawAddress, String code, String clientIp) {
        String address = normalize(channel, rawAddress);
        String addressKey = hasher.addressKey(channel, address);

        if (store.increment(OtpStore.key("verifications", "ip:" + clientIp), properties.window())
                > properties.maxVerificationsPerIp()) {
            throw tooMany(OtpStore.key("verifications", "ip:" + clientIp));
        }
        consume(addressKey, address, code);
        return address;
    }

    private void consume(String addressKey, String address, String code) {
        rejectIfLocked(addressKey);

        String expected = store.code(addressKey);
        if (expected == null) {
            throw OtpRejectedException.of(Reason.EXPIRED);
        }
        if (!OtpHasher.matches(expected, hasher.codeHash(address, code))) {
            long attempts = store.increment(OtpStore.key("attempts", addressKey), properties.lockDuration());
            if (attempts >= properties.maxAttempts()) {
                throw OtpRejectedException.retryAfter(Reason.LOCKED, lock(addressKey));
            }
            throw OtpRejectedException.invalidCode((int) (properties.maxAttempts() - attempts));
        }
        // Deux vérifications simultanées du même bon code : une seule passe.
        if (!store.consumeCode(addressKey)) {
            throw OtpRejectedException.of(Reason.EXPIRED);
        }
        store.clearAttempts(addressKey);
    }

    /**
     * Blocage progressif : chaque nouveau blocage dure deux fois plus longtemps que le précédent, jusqu'au plafond.
     * Un robot qui attend la fin du blocage pour reprendre n'obtient que quelques essais par jour.
     */
    private Duration lock(String addressKey) {
        long locks = store.increment(OtpStore.key("locks", addressKey), properties.maxLockDuration());
        Duration duration = properties.lockDuration(locks);
        store.lock(addressKey, duration);
        return duration;
    }

    private OtpVerified signIn(Channel channel, String address) {
        var existing = channel == Channel.SMS ? accounts.findByPhone(address) : accounts.findByEmail(address);
        Account account = existing.orElseGet(
                () -> channel == Channel.SMS ? Account.withPhone(address) : Account.withEmail(address));
        if (!account.isActive()) {
            throw OtpRejectedException.of(Reason.ACCOUNT_SUSPENDED);
        }
        switch (channel) {
            case SMS -> account.markPhoneVerified(clock.instant());
            case EMAIL -> account.markEmailVerified(clock.instant());
        }
        Account saved = accounts.save(account);
        return new OtpVerified(saved.id(), existing.isEmpty());
    }

    private String normalize(Channel channel, String rawAddress) {
        return switch (channel) {
            case SMS -> {
                try {
                    yield PhoneNumbers.normalize(rawAddress);
                } catch (IllegalArgumentException e) {
                    throw OtpRejectedException.of(Reason.INVALID_PHONE);
                }
            }
            case EMAIL -> {
                String email;
                try {
                    email = Emails.normalize(rawAddress);
                } catch (IllegalArgumentException e) {
                    throw OtpRejectedException.of(Reason.INVALID_EMAIL);
                }
                if (disposableDomains.isDisposable(email)) {
                    throw OtpRejectedException.of(Reason.DISPOSABLE_EMAIL);
                }
                yield email;
            }
        };
    }

    private void rejectIfLocked(String addressKey) {
        Duration locked = store.remaining(OtpStore.key("lock", addressKey));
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
