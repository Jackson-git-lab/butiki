package ci.butiki.commerce.orders;

import ci.butiki.commerce.orders.PromoProblem.Reason;
import ci.butiki.commerce.tenancy.ShopContext;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Utilisations des codes promo : prises à la création de la commande, rendues à son annulation.
 *
 * <p>Tout se passe dans la transaction de la commande, après la commande puis le stock (même ordre partout, pour
 * ne pas créer d'interblocage). La prise est une mise à jour conditionnelle : elle échoue si le code est épuisé ou
 * terminé, et verrouille la ligne du code jusqu'à la fin de la transaction, si bien que deux commandes simultanées
 * ne dépassent jamais le plafond. Le remboursement ne rend pas l'utilisation : la vente a bien eu lieu.
 */
@Component
class PromoRedemptions {

    private final PromoCodeRepository codes;
    private final Clock clock;

    PromoRedemptions(PromoCodeRepository codes, Clock clock) {
        this.codes = codes;
        this.clock = clock;
    }

    /**
     * Prend une utilisation du code pour la commande.
     *
     * @throws PromoRejectedException code épuisé, terminé, désactivé ou plafond par client atteint : à annuler avec la
     *     transaction
     */
    @Transactional
    void redeem(UUID orderId, UUID promoCodeId, String customerPhone, long discountAmount) {
        UUID shopId = ShopContext.require();
        if (codes.takeUse(shopId, promoCodeId) == 0) {
            throw new PromoRejectedException(PromoProblem.of(whyNotTaken(promoCodeId)));
        }
        // La ligne du code est verrouillée : aucune autre commande ne peut compter les utilisations du client avant la
        // fin de celle-ci.
        PromoCode code = codes.findById(new PromoCodeKey(shopId, promoCodeId)).orElseThrow();
        Integer perCustomer = code.getMaxUsesPerCustomer();
        if (perCustomer != null && codes.countActiveUses(shopId, promoCodeId, customerPhone) >= perCustomer) {
            throw new PromoRejectedException(PromoProblem.of(Reason.CUSTOMER_LIMIT));
        }
        codes.recordRedemption(shopId, orderId, promoCodeId, customerPhone, discountAmount);
    }

    /** Rend l'utilisation de la commande annulée. Sans effet si elle l'était déjà ou si la commande n'avait pas de code. */
    @Transactional
    void release(UUID orderId) {
        UUID shopId = ShopContext.require();
        codes.releaseRedemption(shopId, orderId).forEach(id -> codes.giveBackUse(shopId, id));
    }

    /**
     * Fait de nouveau compter l'utilisation d'une commande annulée faute de paiement, quand le paiement arrive en
     * retard et que la commande est reprise. Les plafonds ne sont pas revérifiés : le client a payé.
     */
    @Transactional
    void resume(UUID orderId) {
        UUID shopId = ShopContext.require();
        codes.resumeRedemption(shopId, orderId).forEach(id -> codes.retakeUse(shopId, id));
    }

    /** Pourquoi la prise a échoué ; relu après coup, la ligne n'ayant pas été modifiée. */
    private Reason whyNotTaken(UUID promoCodeId) {
        return codes.findById(new PromoCodeKey(ShopContext.require(), promoCodeId))
                .map(code -> {
                    var now = clock.instant();
                    if (!code.isActive()) {
                        return Reason.INVALID;
                    }
                    if (code.getStartsAt().isAfter(now)) {
                        return Reason.NOT_STARTED;
                    }
                    if (code.getEndsAt() != null && !code.getEndsAt().isAfter(now)) {
                        return Reason.EXPIRED;
                    }
                    return Reason.EXHAUSTED;
                })
                .orElse(Reason.INVALID);
    }
}
