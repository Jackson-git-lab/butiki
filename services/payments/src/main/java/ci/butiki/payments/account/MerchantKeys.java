package ci.butiki.payments.account;

import ci.butiki.payments.jeko.ApiCredentials;
import ci.butiki.payments.jeko.MerchantKey;
import ci.butiki.payments.secrets.SecretCipher;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Ce que le reste du service peut lire d'un compte marchand : son pays, sa clé plateforme et s'il peut encaisser. */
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
     */
    public record Merchant(String country, boolean ready, MerchantKey key) {}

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
                                account.storeId)));
    }
}
