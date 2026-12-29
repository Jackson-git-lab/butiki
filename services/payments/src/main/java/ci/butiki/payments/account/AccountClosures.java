package ci.butiki.payments.account;

import ci.butiki.payments.jeko.JekoException;
import ci.butiki.payments.jeko.JekoPartner;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Fermeture du compte de paiement d'une boutique fermée. Rien n'est effacé tant que l'argent des commandes n'est pas
 * soldé : les clés servent encore à le reverser ou à le rendre. Ensuite l'abonnement aux webhooks est supprimé chez
 * Jèko, puis les clés et le numéro sont effacés. Chaque étape peut être rejouée après une panne.
 */
@Service
class AccountClosures {

    private static final Logger LOG = LoggerFactory.getLogger(AccountClosures.class);
    private static final int BATCH = 20;

    private final AccountClosureStore closures;
    private final MerchantAccountStore accounts;
    private final JekoPartner partner;
    private final AccountProperties properties;
    private final Duration retryDelay;

    AccountClosures(
            AccountClosureStore closures,
            MerchantAccountStore accounts,
            JekoPartner partner,
            AccountProperties properties,
            @Value("${butiki.payments.closure.retry-delay:10m}") Duration retryDelay) {
        this.closures = closures;
        this.accounts = accounts;
        this.partner = partner;
        this.properties = properties;
        this.retryDelay = retryDelay;
    }

    /** Fait avancer les fermetures dont l'heure est venue. */
    void processDue() {
        for (UUID shopId : closures.claimDue(retryDelay, BATCH)) {
            try {
                close(shopId);
            } catch (RuntimeException e) {
                LOG.error("Fermeture du compte de la boutique {} impossible", shopId, e);
            }
        }
    }

    private void close(UUID shopId) {
        if (accounts.find(shopId).isEmpty()) {
            closures.completeWithoutAccount(shopId);
            return;
        }
        var account = accounts.claim(shopId, properties.account().lease()).orElse(null);
        if (account == null) {
            return;
        }
        try {
            var pending = closures.pending(shopId);
            if (!pending.none()) {
                LOG.warn("Fermeture de la boutique {} en attente, argent à solder : {}", shopId, pending);
                return;
            }
            if (account.businessId != null) {
                partner.webhookSubscriptionIds(account.businessId)
                        .forEach(id -> partner.deleteWebhookSubscription(account.businessId, id));
            }
            if (!closures.close(account)) {
                LOG.warn("Fermeture de la boutique {} reportée : le compte ou son argent a changé", shopId);
            }
        } catch (JekoException e) {
            LOG.warn("Fermeture de la boutique {} à reprendre : {}", shopId, e.getMessage());
        } finally {
            accounts.release(account);
        }
    }
}
