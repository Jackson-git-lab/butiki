package ci.butiki.payments.payment;

import ci.butiki.payments.account.MerchantKeys;
import ci.butiki.payments.account.PlatformAccounts;
import ci.butiki.payments.jeko.MerchantKey;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Choisit la clé Jèko d'un paiement d'après ce qu'il paie, jamais d'après sa seule boutique : une commande va dans le
 * magasin du commerçant, un abonnement dans celui de Butiki. Une demande d'abonnement faite avec la clé du commerçant
 * mettrait l'argent chez lui.
 */
@Component
class PaymentKeys {

    private final MerchantKeys merchants;
    private final PlatformAccounts platform;

    PaymentKeys(MerchantKeys merchants, PlatformAccounts platform) {
        this.merchants = merchants;
        this.platform = platform;
    }

    /** Clé pour créer une demande : vide si le compte n'accepte pas de nouveau paiement. */
    Optional<MerchantKey> forRequest(Payment payment) {
        return switch (payment.purpose) {
            case ORDER ->
                merchants
                        .find(payment.shopId)
                        .filter(merchant -> merchant.ready() && !merchants.closing(payment.shopId))
                        .map(MerchantKeys.Merchant::key);
            case SUBSCRIPTION -> platform.find(payment.platformCountry).map(PlatformAccounts.Platform::key);
        };
    }

    /** Clé pour relire un paiement existant : le compte du commerçant peut ne plus être prêt. */
    Optional<MerchantKey> forCheck(Payment payment) {
        return switch (payment.purpose) {
            case ORDER -> merchants.find(payment.shopId).map(MerchantKeys.Merchant::key);
            case SUBSCRIPTION -> platform.find(payment.platformCountry).map(PlatformAccounts.Platform::key);
        };
    }
}
