package ci.butiki.commerce.orders;

import ci.butiki.commerce.payment.OnlineCharge;
import ci.butiki.commerce.tenancy.ShopProfile;
import java.util.Currency;
import java.util.List;
import java.util.UUID;

/**
 * Commande à créer, déjà vérifiée (prix et stock relus dans le catalogue, numéro attribué).
 *
 * @param currency devise de la boutique ; les montants sont en unités mineures de cette devise
 * @param delivery remise de la commande ; null pour une commande créée sans adresse
 * @param idempotencyKey clé envoyée par le client, pour ne créer qu'une commande par envoi ; null sans clé
 * @param requestHash empreinte de la demande, rangée avec la clé
 * @param shop profil de la boutique, pour l'événement seulement (rien n'est enregistré) ; peut être null
 * @param charge frais et total du paiement en ligne ; null sans frais
 * @param discountAmount remise du code promo, déduite des articles ; 0 sans code
 * @param promoCode code promo appliqué, normalisé ; null sans code
 * @param clientIpHash empreinte de l'adresse IP du client, pour l'événement seulement (rien n'est enregistré) ; null
 *     sans adresse
 * @param smsConsentVersion version du libellé de consentement SMS que le client a vue ; null sans version
 */
public record NewOrder(
        String number,
        PaymentMethod paymentMethod,
        Customer customer,
        List<OrderLine> lines,
        long deliveryAmount,
        Currency currency,
        DeliveryAddress delivery,
        boolean smsMarketingConsent,
        UUID idempotencyKey,
        String requestHash,
        ShopProfile shop,
        OnlineCharge charge,
        long discountAmount,
        String promoCode,
        String clientIpHash,
        String smsConsentVersion) {

    public NewOrder(
            String number,
            PaymentMethod paymentMethod,
            Customer customer,
            List<OrderLine> lines,
            long deliveryAmount,
            Currency currency,
            DeliveryAddress delivery,
            boolean smsMarketingConsent,
            UUID idempotencyKey,
            String requestHash,
            ShopProfile shop,
            OnlineCharge charge,
            long discountAmount,
            String promoCode,
            String clientIpHash) {
        this(
                number,
                paymentMethod,
                customer,
                lines,
                deliveryAmount,
                currency,
                delivery,
                smsMarketingConsent,
                idempotencyKey,
                requestHash,
                shop,
                charge,
                discountAmount,
                promoCode,
                clientIpHash,
                null);
    }

    public NewOrder(
            String number,
            PaymentMethod paymentMethod,
            Customer customer,
            List<OrderLine> lines,
            long deliveryAmount,
            Currency currency,
            DeliveryAddress delivery,
            boolean smsMarketingConsent,
            UUID idempotencyKey,
            String requestHash,
            ShopProfile shop,
            OnlineCharge charge,
            long discountAmount,
            String promoCode) {
        this(
                number,
                paymentMethod,
                customer,
                lines,
                deliveryAmount,
                currency,
                delivery,
                smsMarketingConsent,
                idempotencyKey,
                requestHash,
                shop,
                charge,
                discountAmount,
                promoCode,
                null);
    }

    public NewOrder(
            String number,
            PaymentMethod paymentMethod,
            Customer customer,
            List<OrderLine> lines,
            long deliveryAmount,
            Currency currency,
            DeliveryAddress delivery,
            boolean smsMarketingConsent,
            UUID idempotencyKey,
            String requestHash,
            ShopProfile shop,
            OnlineCharge charge) {
        this(
                number,
                paymentMethod,
                customer,
                lines,
                deliveryAmount,
                currency,
                delivery,
                smsMarketingConsent,
                idempotencyKey,
                requestHash,
                shop,
                charge,
                0,
                null);
    }

    public NewOrder(
            String number,
            PaymentMethod paymentMethod,
            Customer customer,
            List<OrderLine> lines,
            long deliveryAmount,
            Currency currency) {
        this(
                number,
                paymentMethod,
                customer,
                lines,
                deliveryAmount,
                currency,
                null,
                false,
                null,
                null,
                null,
                null,
                0,
                null);
    }
}
