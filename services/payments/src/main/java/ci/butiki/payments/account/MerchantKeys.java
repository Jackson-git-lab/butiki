package ci.butiki.payments.account;

import ci.butiki.payments.jeko.ApiCredentials;
import ci.butiki.payments.jeko.MerchantKey;
import ci.butiki.payments.secrets.SecretCipher;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Ce que le reste du service peut lire d'un compte marchand : son pays, ses secrets et s'il peut encaisser. */
@Component
public class MerchantKeys {

    private final MerchantAccountStore store;
    private final SecretCipher cipher;

    MerchantKeys(MerchantAccountStore store, SecretCipher cipher) {
        this.store = store;
        this.cipher = cipher;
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
                        account.payoutsHoldUntil));
    }

    /** Secret de signature des webhooks du marchand ; vide tant qu'il n'est pas abonné. */
    public Optional<String> webhookSecret(UUID shopId) {
        return store.find(shopId)
                .filter(account -> account.webhookSecret != null)
                .map(account -> cipher.decrypt(account.webhookSecret, shopId, "webhook_secret_enc"));
    }
}
