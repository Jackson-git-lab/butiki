package ci.butiki.payments.account;

import ci.butiki.payments.account.AccountRejectedException.Reason;
import ci.butiki.payments.jeko.ApiCredentials;
import ci.butiki.payments.jeko.ApiKey;
import ci.butiki.payments.jeko.Business;
import ci.butiki.payments.jeko.BusinessOnboarding;
import ci.butiki.payments.jeko.Compliance;
import ci.butiki.payments.jeko.ComplianceStatus;
import ci.butiki.payments.jeko.ComplianceType;
import ci.butiki.payments.jeko.JekoException;
import ci.butiki.payments.jeko.JekoMerchant;
import ci.butiki.payments.jeko.JekoPartner;
import ci.butiki.payments.jeko.MerchantKey;
import ci.butiki.payments.jeko.NewContact;
import ci.butiki.payments.jeko.PaymentMethod;
import ci.butiki.payments.jeko.PhoneAlreadyInUseException;
import ci.butiki.payments.jeko.Store;
import ci.butiki.payments.jeko.WebhookSubscription;
import ci.butiki.payments.secrets.NumberFingerprint;
import ci.butiki.payments.secrets.SecretCipher;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Compte de paiement d'une boutique : inscription chez Jèko, vérification d'identité, puis contact Wave.
 *
 * <p>Chaque étape réussie est enregistrée aussitôt : après une panne, la demande suivante reprend où elle en était.
 */
@Service
class PaymentAccounts {

    private static final Logger LOG = LoggerFactory.getLogger(PaymentAccounts.class);
    private static final Duration OPTIONS_TTL = Duration.ofHours(24);

    private final MerchantAccountStore store;
    private final AccountClosureStore closures;
    private final JekoPartner partner;
    private final JekoMerchant merchant;
    private final ShopLookup shops;
    private final SecretCipher cipher;
    private final NumberFingerprint fingerprint;
    private final AccountProperties properties;
    private final PayoutNumberProperties numberSettings;
    private final IdentityOtp identity;
    private final Clock clock;

    private volatile CachedOptions options;

    PaymentAccounts(
            MerchantAccountStore store,
            AccountClosureStore closures,
            JekoPartner partner,
            JekoMerchant merchant,
            ShopLookup shops,
            SecretCipher cipher,
            NumberFingerprint fingerprint,
            AccountProperties properties,
            PayoutNumberProperties numberSettings,
            IdentityOtp identity,
            Clock clock) {
        this.store = store;
        this.closures = closures;
        this.partner = partner;
        this.merchant = merchant;
        this.shops = shops;
        this.cipher = cipher;
        this.fingerprint = fingerprint;
        this.properties = properties;
        this.numberSettings = numberSettings;
        this.identity = identity;
        this.clock = clock;
    }

    /** État du compte ; relit au passage une vérification en cours qui n'a pas été consultée récemment. */
    PaymentAccountResponse view(UUID shopId) {
        var account = store.find(shopId).orElse(null);
        if (account == null) {
            return PaymentAccountResponse.NOT_STARTED;
        }
        Instant stale = clock.instant().minus(properties.account().refreshAfter());
        if (account.nextCheckAt != null && account.lastCheckedAt.isBefore(stale)) {
            refresh(shopId);
            account = store.find(shopId).orElseThrow();
        }
        return PaymentAccountResponse.of(account, null);
    }

    PaymentAccountOptions options(UUID shopId, String accessToken) {
        openCountry(shops.find(shopId, accessToken).country());
        CachedOptions cached = options;
        if (cached == null || clock.instant().isAfter(cached.until)) {
            cached = new CachedOptions(
                    new PaymentAccountOptions(partner.cities(), partner.activityCategories()),
                    clock.instant().plus(OPTIONS_TTL));
            options = cached;
        }
        return cached.value;
    }

    /** Inscrit le commerçant (ou reprend son inscription) et lance la vérification d'identité. */
    PaymentAccountResponse open(
            UUID shopId, UUID actor, Instant authTime, PaymentAccountRequest request, String accessToken) {
        BusinessOnboarding onboarding = request.toOnboarding(LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC));
        ShopLookup.Shop shop = shops.find(shopId, accessToken);
        openCountry(shop.country());
        requireOpenShop(shopId);

        String number = request.payoutNumber();
        store.createDraft(
                shopId,
                shop.country(),
                onboarding.business().name(),
                cipher.encrypt(number, shopId, "payout_number_enc"),
                fingerprint.of(number),
                NumberFingerprint.mask(number));

        return claimed(shopId, account -> {
            if (account.status == AccountStatus.READY || account.status == AccountStatus.SUSPENDED) {
                throw new AccountRejectedException(Reason.ALREADY_ACTIVE);
            }
            // Tant que rien n'a été reversé, une faute de frappe dans le numéro se corrige ici.
            changePayoutNumber(account, number, request.payoutNumberCode(), actor, authTime, accessToken);
            if (account.businessId == null) {
                onboard(account, onboarding, actor);
            }
            return finishSetup(account, actor);
        });
    }

    /** Envoie le code qui permet de remplacer le numéro enregistré tant que le compte n'est pas actif. */
    void sendNumberCode(UUID shopId, Instant authTime, String number, String language, String accessToken) {
        requireRecentLogin(authTime);
        if (number == null || !PaymentAccountRequest.phone(number)) {
            throw AccountRejectedException.invalid(List.of("payoutNumber"));
        }
        requireOpenShop(shopId);
        var account = store.find(shopId).orElseThrow(() -> new AccountRejectedException(Reason.INCOMPLETE));
        if (account.status == AccountStatus.READY || account.status == AccountStatus.SUSPENDED) {
            throw new AccountRejectedException(Reason.ALREADY_ACTIVE);
        }
        if (fingerprint.of(number).equals(account.payoutNumberHash)) {
            throw new AccountRejectedException(Reason.SAME_NUMBER);
        }
        identity.sendCode(shopId, accessToken, number, language);
    }

    /** Nouveau lien de vérification, ou reprise d'une inscription interrompue après la création de l'entreprise. */
    PaymentAccountResponse verify(UUID shopId, UUID actor, String accessToken) {
        var existing = store.find(shopId).orElseThrow(() -> new AccountRejectedException(Reason.INCOMPLETE));
        openCountry(shops.find(shopId, accessToken).country());
        return claimed(existing.shopId, account -> {
            if (account.status == AccountStatus.READY || account.status == AccountStatus.SUSPENDED) {
                throw new AccountRejectedException(Reason.ALREADY_ACTIVE);
            }
            if (account.businessId == null) {
                throw new AccountRejectedException(Reason.INCOMPLETE);
            }
            return finishSetup(account, actor);
        });
    }

    /** Relit la vérification en cours chez Jèko. Sans effet si un autre traitement tient le compte. */
    void refresh(UUID shopId) {
        reread(shopId, false);
    }

    /**
     * Relit la vérification qu'un webhook annonce terminée, même si les lectures planifiées ont cessé.
     *
     * @return faux s'il faudra recommencer : compte occupé, Jèko indisponible ou résultat pas encore lisible
     */
    boolean notified(UUID shopId) {
        return reread(shopId, true);
    }

    private boolean reread(UUID shopId, boolean notified) {
        var account = store.claim(shopId, properties.account().lease()).orElse(null);
        if (account == null) {
            return store.find(shopId).isEmpty();
        }
        try {
            // Boutique en cours de fermeture : le compte ne s'ouvre plus et n'est plus relu.
            if (closures.requested(shopId)) {
                if (account.nextCheckAt != null) {
                    account.nextCheckAt = null;
                    store.save(account, null);
                }
                return true;
            }
            if (notified ? !account.awaitsVerification() : account.nextCheckAt == null) {
                return true;
            }
            // Écrit avant les appels : une panne de Jèko ne fait pas boucler sur le même compte.
            scheduleNextCheck(account);
            store.save(account, null);
            if (account.kycStatus != ComplianceStatus.SUCCEEDED) {
                apply(account, partner.compliance(account.complianceId));
                store.save(account, null);
            }
            if (account.kycStatus == ComplianceStatus.SUCCEEDED) {
                activate(account, null);
            }
            return account.kycStatus == ComplianceStatus.SUCCEEDED || account.kycStatus == ComplianceStatus.FAILED;
        } catch (JekoException e) {
            LOG.warn("Vérification de la boutique {} à relire : {}", shopId, e.getMessage());
            return false;
        } finally {
            store.release(account);
        }
    }

    private <T> T claimed(UUID shopId, Function<MerchantAccount, T> work) {
        var claimed = store.claim(shopId, properties.account().lease());
        if (claimed.isEmpty()) {
            // Sans ligne à réserver parce que la boutique ferme : ce n'est pas un compte occupé.
            requireOpenShop(shopId);
            throw new AccountRejectedException(Reason.BUSY);
        }
        var account = claimed.get();
        try {
            requireOpenShop(shopId);
            return work.apply(account);
        } finally {
            store.release(account);
        }
    }

    private void requireOpenShop(UUID shopId) {
        if (closures.requested(shopId)) {
            throw new AccountRejectedException(Reason.CLOSED);
        }
    }

    /**
     * Remplacer le numéro détournerait les futurs reversements : connexion récente et code reçu sur le nouveau numéro,
     * comme pour un compte actif.
     */
    private void changePayoutNumber(
            MerchantAccount account, String number, String code, UUID actor, Instant authTime, String accessToken) {
        String hash = fingerprint.of(number);
        if (hash.equals(account.payoutNumberHash)) {
            return;
        }
        requireRecentLogin(authTime);
        if (code == null || code.isBlank()) {
            throw new AccountRejectedException(Reason.NUMBER_CODE_REQUIRED);
        }
        if (!code.matches("\\d{6}")) {
            throw AccountRejectedException.invalid(List.of("payoutNumberCode"));
        }
        identity.verifyCode(account.shopId, accessToken, number, code);
        account.payoutNumber = cipher.encrypt(number, account.shopId, "payout_number_enc");
        account.payoutNumberHash = hash;
        account.payoutNumberMasked = NumberFingerprint.mask(number);
        store.save(account, actor);
    }

    private void requireRecentLogin(Instant authTime) {
        if (authTime == null || authTime.isBefore(clock.instant().minus(numberSettings.recentLogin()))) {
            throw new AccountRejectedException(Reason.LOGIN_TOO_OLD);
        }
    }

    private void onboard(MerchantAccount account, BusinessOnboarding onboarding, UUID actor) {
        Business business;
        try {
            business = partner.onboard(onboarding);
        } catch (PhoneAlreadyInUseException e) {
            // Compte Jèko existant : pas de rattachement pour l'instant, le support prend le relais.
            throw new AccountRejectedException(Reason.EXISTING_JEKO_ACCOUNT);
        }
        account.businessName = onboarding.business().name();
        account.businessId = business.id();
        account.status = AccountStatus.ONBOARDED;
        store.save(account, actor);
    }

    private PaymentAccountResponse finishSetup(MerchantAccount account, UUID actor) {
        if (account.apiKey == null) {
            createKey(account, actor);
        }
        if (!account.feeCatalogAssigned) {
            partner.assignFeeCatalog(
                    account.businessId, openCountry(account.country).feeCatalogId());
            account.feeCatalogAssigned = true;
            store.save(account, actor);
        }
        if (account.webhookSecret == null) {
            subscribe(account, actor);
        }

        URI url = null;
        if (account.kycStatus != ComplianceStatus.SUCCEEDED) {
            // La vérification connue est relue d'abord : réussie entre-temps, elle n'est pas redemandée.
            Compliance compliance = account.complianceId == null ? null : partner.compliance(account.complianceId);
            if (compliance == null || compliance.status() == ComplianceStatus.FAILED) {
                compliance = partner.startCompliance(
                        account.businessId,
                        ComplianceType.KYC,
                        properties.account().returnUrl());
                account.complianceId = compliance.id();
            }
            account.kycStartedAt = clock.instant();
            scheduleNextCheck(account);
            apply(account, compliance);
            store.save(account, actor);
            if (compliance.status() == ComplianceStatus.PENDING || compliance.status() == ComplianceStatus.SUBMITTED) {
                url = compliance.url();
            }
        }
        if (account.kycStatus == ComplianceStatus.SUCCEEDED) {
            activate(account, actor);
        }
        return PaymentAccountResponse.of(account, url);
    }

    private void createKey(MerchantAccount account, UUID actor) {
        ApiKey key = partner.createPlatformKey(account.businessId);
        List<Store> stores = merchant.stores(key.credentials());
        if (stores.size() != 1) {
            throw new IllegalStateException(
                    "Magasin dédié introuvable pour la boutique " + account.shopId + " : " + stores.size());
        }
        account.storeId = stores.getFirst().id();
        account.apiKeyId = cipher.encrypt(key.credentials().keyId(), account.shopId, "api_key_id_enc");
        account.apiKey = cipher.encrypt(key.credentials().key(), account.shopId, "api_key_enc");
        store.save(account, actor);
    }

    private void subscribe(MerchantAccount account, UUID actor) {
        URI url = URI.create(properties.account().webhookUrl() + "/" + account.shopId);
        WebhookSubscription subscription;
        try {
            subscription = partner.subscribeWebhooks(account.businessId, url);
        } catch (JekoException e) {
            if (e.status() != 409) {
                throw e;
            }
            // Un abonnement existe dont le secret est perdu (réponse jamais reçue) : le remplacer.
            partner.webhookSubscriptionIds(account.businessId)
                    .forEach(id -> partner.deleteWebhookSubscription(account.businessId, id));
            subscription = partner.subscribeWebhooks(account.businessId, url);
        }
        account.webhookSecret = cipher.encrypt(subscription.secret(), account.shopId, "webhook_secret_enc");
        store.save(account, actor);
    }

    private static void apply(MerchantAccount account, Compliance compliance) {
        account.kycStatus = compliance.status();
        account.status = switch (compliance.status()) {
            case PENDING -> AccountStatus.KYC_PENDING;
            // Réussie mais sans contact Wave : encore en cours pour le commerçant.
            case SUBMITTED, SUCCEEDED -> AccountStatus.KYC_SUBMITTED;
            case FAILED -> AccountStatus.KYC_FAILED;
        };
        if (compliance.status() == ComplianceStatus.FAILED) {
            account.nextCheckAt = null;
        }
    }

    private void activate(MerchantAccount account, UUID actor) {
        MerchantKey key = new MerchantKey(
                new ApiCredentials(
                        cipher.decrypt(account.apiKeyId, account.shopId, "api_key_id_enc"),
                        cipher.decrypt(account.apiKey, account.shopId, "api_key_enc")),
                account.storeId);
        String number = cipher.decrypt(account.payoutNumber, account.shopId, "payout_number_enc");
        account.payoutContactId = merchant.createContact(
                        key, new NewContact(account.businessName, PaymentMethod.WAVE, number))
                .id();
        account.status = AccountStatus.READY;
        account.nextCheckAt = null;
        store.save(account, actor);
    }

    private void scheduleNextCheck(MerchantAccount account) {
        Instant now = clock.instant();
        account.lastCheckedAt = now;
        account.nextCheckAt =
                now.isBefore(account.kycStartedAt.plus(properties.account().checkFor()))
                        ? now.plus(properties.account().checkInterval())
                        : null;
    }

    /** @throws AccountRejectedException si le pays n'est pas ouvert, ou Jèko pas encore configuré pour lui */
    private AccountProperties.Country openCountry(String country) {
        var settings = properties.online().get(country);
        if (settings == null) {
            throw new AccountRejectedException(Reason.COUNTRY_UNAVAILABLE);
        }
        if (settings.feeCatalogId().isBlank()) {
            // Sans catalogue de frais, la commission ne serait pas prélevée.
            throw new AccountRejectedException(Reason.UNAVAILABLE);
        }
        return settings;
    }

    private record CachedOptions(PaymentAccountOptions value, Instant until) {}
}
