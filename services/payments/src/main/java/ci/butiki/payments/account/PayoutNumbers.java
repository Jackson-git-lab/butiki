package ci.butiki.payments.account;

import ci.butiki.payments.account.AccountRejectedException.Reason;
import ci.butiki.payments.account.PayoutNumberChange.Status;
import ci.butiki.payments.jeko.JekoException;
import ci.butiki.payments.jeko.JekoMerchant;
import ci.butiki.payments.jeko.NewContact;
import ci.butiki.payments.jeko.PaymentMethod;
import ci.butiki.payments.secrets.NumberFingerprint;
import ci.butiki.payments.secrets.SecretCipher;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Changement du numéro Wave qui reçoit l'argent d'une boutique, cible préférée d'un voleur de compte : connexion
 * récente, code reçu sur le nouveau numéro, alerte à l'ancien avec un lien d'annulation, puis retenue des
 * reversements. Le nouveau contact n'est créé chez Jèko qu'à la fin de la retenue.
 */
@Service
class PayoutNumbers {

    private static final Logger LOG = LoggerFactory.getLogger(PayoutNumbers.class);
    private static final Pattern PHONE = Pattern.compile("\\+[1-9]\\d{7,14}");
    private static final String NUMBER_COLUMN = "payout_number_enc";
    private static final String NEW_NUMBER_COLUMN = "new_number_enc";

    private final PayoutNumberStore changes;
    private final MerchantAccountStore accounts;
    private final MerchantKeys keys;
    private final JekoMerchant merchant;
    private final IdentityOtp identity;
    private final SecretCipher cipher;
    private final NumberFingerprint fingerprint;
    private final PayoutNumberProperties settings;
    private final AccountProperties properties;
    private final Clock clock;

    PayoutNumbers(
            PayoutNumberStore changes,
            MerchantAccountStore accounts,
            MerchantKeys keys,
            JekoMerchant merchant,
            IdentityOtp identity,
            SecretCipher cipher,
            NumberFingerprint fingerprint,
            PayoutNumberProperties settings,
            AccountProperties properties,
            Clock clock) {
        this.changes = changes;
        this.accounts = accounts;
        this.keys = keys;
        this.merchant = merchant;
        this.identity = identity;
        this.cipher = cipher;
        this.fingerprint = fingerprint;
        this.settings = settings;
        this.properties = properties;
        this.clock = clock;
    }

    PayoutNumberResponse view(UUID shopId) {
        var change = changes.findOpen(shopId).orElse(null);
        Instant next = changes.lastConfirmed(shopId)
                .map(last -> last.plus(settings.every()))
                .filter(date -> date.isAfter(clock.instant()))
                .orElse(null);
        if (change == null) {
            return new PayoutNumberResponse(null, null, next);
        }
        return new PayoutNumberResponse(change.newNumberMasked(), change.effectiveAt(), next);
    }

    /** Envoie le code au nouveau numéro. */
    PayoutNumberResponse request(
            UUID shopId, UUID actor, Instant authTime, String number, String language, String accessToken) {
        requireRecentLogin(authTime);
        if (number == null || !PHONE.matcher(number).matches()) {
            throw AccountRejectedException.invalid(List.of("payoutNumber"));
        }
        var account = readyAccount(shopId);
        String hash = fingerprint.of(number);
        if (hash.equals(account.payoutNumberHash)) {
            throw new AccountRejectedException(Reason.SAME_NUMBER);
        }
        requireDelaySinceLast(shopId);
        // Un changement confirmé attend encore d'être appliqué : il faut d'abord l'annuler.
        if (confirmed(shopId) != null) {
            throw new AccountRejectedException(Reason.CHANGED_RECENTLY);
        }
        identity.sendCode(shopId, accessToken, number, language);
        changes.request(
                shopId, cipher.encrypt(number, shopId, NEW_NUMBER_COLUMN), hash, NumberFingerprint.mask(number), actor);
        return view(shopId);
    }

    /** Vérifie le code, prévient l'ancien numéro, puis retient les reversements. */
    PayoutNumberResponse confirm(UUID shopId, Instant authTime, String code, String accessToken) {
        requireRecentLogin(authTime);
        if (code == null || !code.matches("\\d{6}")) {
            throw AccountRejectedException.invalid(List.of("code"));
        }
        var account = readyAccount(shopId);
        var change = changes.findOpen(shopId)
                .filter(open -> open.status() == Status.AWAITING_CODE)
                .orElseThrow(() -> new AccountRejectedException(Reason.NO_CHANGE));
        requireDelaySinceLast(shopId);
        String number = cipher.decrypt(change.newNumber(), shopId, NEW_NUMBER_COLUMN);
        identity.verifyCode(shopId, accessToken, number, code);

        CancelToken token = CancelToken.create(shopId);
        // Avant d'enregistrer : aucun changement sans alerte.
        identity.notifyChange(
                shopId,
                accessToken,
                cipher.decrypt(account.payoutNumber, shopId, NUMBER_COLUMN),
                change.newNumberMasked(),
                URI.create(settings.cancelUrl() + "#" + token.value()));
        if (!changes.confirm(change, account.payoutNumberMasked, clock.instant().plus(settings.hold()), token.hash())) {
            throw new AccountRejectedException(Reason.NO_CHANGE);
        }
        return view(shopId);
    }

    /** Annulation par le propriétaire connecté. */
    void cancel(UUID shopId, UUID actor) {
        var change = confirmed(shopId);
        if (change == null || !changes.cancel(change, currentMasked(shopId), actor)) {
            throw new AccountRejectedException(Reason.NO_CHANGE);
        }
    }

    /**
     * Annulation par le lien reçu, sans connexion : le voleur tient peut-être le compte. Rejouer le lien est sans
     * effet ; faux s'il est inconnu ou que le numéro est déjà changé.
     */
    boolean cancelByLink(String rawToken) {
        var token = CancelToken.parse(rawToken).orElse(null);
        if (token == null) {
            return false;
        }
        var change = confirmed(token.shopId());
        if (change != null && change.cancelTokenHash().equals(token.hash())) {
            if (changes.cancel(change, currentMasked(token.shopId()), null)) {
                return true;
            }
        }
        return changes.cancelledBy(token.shopId(), token.hash());
    }

    /** Fin de la retenue : nouveau contact chez Jèko, puis reprise des reversements. */
    void apply(UUID shopId) {
        var account = accounts.claim(shopId, properties.account().lease()).orElse(null);
        if (account == null) {
            return;
        }
        try {
            var change = confirmed(shopId);
            if (change == null || change.effectiveAt().isAfter(clock.instant())) {
                return;
            }
            String number = cipher.decrypt(change.newNumber(), shopId, NEW_NUMBER_COLUMN);
            var key = keys.find(shopId).orElseThrow().key();
            account.payoutContactId = merchant.createContact(
                            key, new NewContact(account.businessName, PaymentMethod.WAVE, number))
                    .id();
            account.payoutNumber = cipher.encrypt(number, shopId, NUMBER_COLUMN);
            account.payoutNumberHash = change.newNumberHash();
            account.payoutNumberMasked = change.newNumberMasked();
            changes.apply(change, () -> accounts.save(account, change.actor()));
        } catch (JekoException e) {
            // Les reversements restent retenus ; la tâche réessaie.
            LOG.warn("Nouveau numéro de la boutique {} à appliquer : {}", shopId, e.getMessage());
        } finally {
            accounts.release(account);
        }
    }

    private PayoutNumberChange confirmed(UUID shopId) {
        return changes.findOpen(shopId)
                .filter(open -> open.status() == Status.CONFIRMED)
                .orElse(null);
    }

    private String currentMasked(UUID shopId) {
        return accounts.find(shopId).orElseThrow().payoutNumberMasked;
    }

    private MerchantAccount readyAccount(UUID shopId) {
        return accounts.find(shopId)
                .filter(account -> account.status == AccountStatus.READY)
                .orElseThrow(() -> new AccountRejectedException(Reason.NOT_READY));
    }

    private void requireRecentLogin(Instant authTime) {
        if (authTime == null || authTime.isBefore(clock.instant().minus(settings.recentLogin()))) {
            throw new AccountRejectedException(Reason.LOGIN_TOO_OLD);
        }
    }

    private void requireDelaySinceLast(UUID shopId) {
        var last = changes.lastConfirmed(shopId);
        if (last.isPresent() && last.get().plus(settings.every()).isAfter(clock.instant())) {
            throw new AccountRejectedException(Reason.CHANGED_RECENTLY);
        }
    }
}
