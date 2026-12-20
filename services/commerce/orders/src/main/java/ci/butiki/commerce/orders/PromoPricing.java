package ci.butiki.commerce.orders;

import ci.butiki.commerce.orders.PromoProblem.Reason;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Calcul de la remise d'un code promo, le même pour le panier et pour la commande.
 *
 * <p>Tout est en entiers, en unités mineures de la devise du panier : aucun flottant, aucune règle propre à un pays.
 * La remise ne porte que sur les articles ; la livraison n'est jamais remisée (mais elle peut devenir offerte, car
 * ses frais se calculent sur le sous-total après remise). Les plafonds d'utilisation (total, par client) ne se
 * vérifient pas ici : ils se prennent à la commande, de façon atomique ({@link PromoRedemptions}).
 */
@Component
class PromoPricing {

    static final Pattern CODE = Pattern.compile("^[A-Z0-9-]{3,32}$");

    private final PromoCodeRepository codes;
    private final Clock clock;

    PromoPricing(PromoCodeRepository codes, Clock clock) {
        this.codes = codes;
        this.clock = clock;
    }

    /** Code tel que le client l'a saisi, nettoyé : majuscules, sans espaces autour ; vide si rien n'a été saisi. */
    static Optional<String> normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(raw.strip().toUpperCase(Locale.ROOT));
    }

    /**
     * Examine un code pour un panier de la boutique courante.
     *
     * @param raw code saisi ; null ou vide : aucune remise, aucun problème
     * @param subtotal montant des articles, avant remise
     */
    @Transactional(readOnly = true)
    PromoEvaluation evaluate(String raw, long subtotal, String currency) {
        Optional<String> code = normalize(raw);
        // Un panier vide n'a rien à remiser : le code sera examiné quand il y aura des articles.
        if (code.isEmpty() || subtotal <= 0) {
            return PromoEvaluation.none();
        }
        if (!CODE.matcher(code.get()).matches()) {
            return PromoEvaluation.rejected(PromoProblem.of(Reason.INVALID));
        }
        return codes.findByCode(code.get())
                .map(found -> evaluate(found, subtotal, currency, clock.instant()))
                .orElseGet(() -> PromoEvaluation.rejected(PromoProblem.of(Reason.INVALID)));
    }

    static PromoEvaluation evaluate(PromoCode code, long subtotal, String currency, Instant now) {
        // Inconnu, désactivé ou d'une autre devise : un seul motif, pour ne rien révéler des codes qui existent.
        if (!code.isActive() || !code.getCurrency().equals(currency)) {
            return PromoEvaluation.rejected(PromoProblem.of(Reason.INVALID));
        }
        if (code.getStartsAt().isAfter(now)) {
            return PromoEvaluation.rejected(PromoProblem.of(Reason.NOT_STARTED));
        }
        if (code.getEndsAt() != null && !code.getEndsAt().isAfter(now)) {
            return PromoEvaluation.rejected(PromoProblem.of(Reason.EXPIRED));
        }
        if (code.getMaxUses() != null && code.getUsedCount() >= code.getMaxUses()) {
            return PromoEvaluation.rejected(PromoProblem.of(Reason.EXHAUSTED));
        }
        if (subtotal < code.getMinOrderAmount()) {
            return PromoEvaluation.rejected(new PromoProblem(Reason.MIN_NOT_REACHED, code.getMinOrderAmount()));
        }
        return PromoEvaluation.applied(code, discount(code, subtotal));
    }

    /**
     * Remise sur ce sous-total : pourcentage arrondi vers le bas puis plafonné, ou montant fixe ; jamais plus que le
     * sous-total.
     */
    static long discount(PromoCode code, long subtotal) {
        long amount;
        if (code.getKind() == PromoKind.PERCENT) {
            long percent = code.getPercentOff();
            // floor(subtotal × percent / 100) sans dépassement : subtotal = 100 q + r.
            amount = subtotal / 100 * percent + subtotal % 100 * percent / 100;
            if (code.getMaxDiscountAmount() != null) {
                amount = Math.min(amount, code.getMaxDiscountAmount());
            }
        } else {
            amount = code.getAmountOff();
        }
        return Math.max(0, Math.min(amount, subtotal));
    }
}
