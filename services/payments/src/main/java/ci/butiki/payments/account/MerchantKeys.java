package ci.butiki.payments.account;

import ci.butiki.payments.jeko.ApiCredentials;
import ci.butiki.payments.jeko.MerchantKey;
import ci.butiki.payments.secrets.SecretCipher;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Ce que le reste du service peut lire d'un compte marchand : son pays, ses secrets et s'il peut encaisser. */
@Component
public class MerchantKeys {

    private final MerchantAccountStore store;
    private final PayoutNumberStore numbers;
    private final SecretCipher cipher;
    private final Clock clock;

    MerchantKeys(MerchantAccountStore store, PayoutNumberStore numbers, SecretCipher cipher, Clock clock) {
        this.store = store;
        this.numbers = numbers;
        this.cipher = cipher;
        this.clock = clock;
    }

    /**
     * @param ready le compte accepte de nouveaux paiements ; la clé reste utile pour relire les anciens
     * @param payoutContactId seul destinataire des reversements de la boutique
     * @param payoutsHoldUntil fin d'une suspension des reversements, ou {@code null}
     */
    public record Merchant(
            String country, boolean ready, MerchantKey key, String payoutContactId, Instant payoutsHoldUntil) {}

    /** Vide tant que la boutique n'a pas sa clé plateforme. */
    public Optional<Merchant> find(UUID shopId) {
        return store.find(shopId)
                .filter(account -> account.apiKey != null)
                .map(account -> new Merchant(
                        account.country,
                        account.status == AccountStatus.READY,
                        new MerchantKey(
                                new ApiCredentials(
                                        cipher.decrypt(account.apiKeyId, shopId, "api_key_id_enc"),
                                        cipher.decrypt(account.apiKey, shopId, "api_key_enc")),
                                account.storeId),
                        account.payoutContactId,
                        holdUntil(shopId, account.payoutsHoldUntil)));
    }

    /** Passée l'échéance, rien ne doit partir vers l'ancien numéro tant que le nouveau n'est pas appliqué. */
    private Instant holdUntil(UUID shopId, Instant recorded) {
        if (recorded == null || !numbers.awaitsApplication(shopId)) {
            return recorded;
        }
        Instant soon = clock.instant().plus(Duration.ofMinutes(1));
        return recorded.isAfter(soon) ? recorded : soon;
    }

    /** Secret de signature des webhooks du marchand ; vide tant qu'il n'est pas abonné. */
    public Optional<String> webhookSecret(UUID shopId) {
        return store.find(shopId)
                .filter(account -> account.webhookSecret != null)
                .map(account -> cipher.decrypt(account.webhookSecret, shopId, "webhook_secret_enc"));
    }
}
