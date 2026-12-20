package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/**
 * Code promo tel que le commerçant le règle. La devise n'y figure pas : elle est toujours celle de la boutique, posée
 * par le serveur.
 *
 * @param code lettres, chiffres et tirets (3 à 32), sans tenir compte de la casse ; non modifiable une fois utilisé
 * @param kind PERCENT ou FIXED ; non modifiable une fois le code utilisé
 * @param percentOff 1 à 100, pour PERCENT seulement
 * @param amountOff montant fixe en unités mineures, pour FIXED seulement
 * @param maxDiscountAmount plafond de la remise, pour PERCENT seulement ; absent : sans plafond
 * @param minOrderAmount sous-total minimum du panier avant remise ; absent : 0
 * @param startsAt début de validité ; absent : maintenant (à la création), inchangé (à la modification)
 * @param endsAt fin de validité, exclue ; absent : sans fin
 * @param maxUses nombre total d'utilisations ; absent : sans plafond
 * @param maxUsesPerCustomer utilisations par numéro de téléphone ; absent : sans plafond
 * @param active actif dès la création ; absent : oui (ignoré à la modification : voir activate et deactivate)
 */
public record PromoCodeRequest(
        String code,
        PromoKind kind,
        Integer percentOff,
        Long amountOff,
        Long maxDiscountAmount,
        Long minOrderAmount,
        Instant startsAt,
        Instant endsAt,
        Integer maxUses,
        Integer maxUsesPerCustomer,

        @Schema(description = "Actif dès la création ; true par défaut")
        Boolean active) {}
