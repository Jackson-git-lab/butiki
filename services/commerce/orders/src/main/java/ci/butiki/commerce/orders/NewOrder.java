package ci.butiki.commerce.orders;

import java.util.List;
import java.util.UUID;

/**
 * Commande à créer, déjà vérifiée (prix et stock relus dans le catalogue, numéro attribué).
 *
 * @param delivery remise de la commande ; null pour une commande créée sans adresse
 * @param idempotencyKey clé envoyée par le client, pour ne créer qu'une commande par envoi ; null sans clé
 * @param requestHash empreinte de la demande, rangée avec la clé
 * @param shopName nom de la boutique, pour l'événement seulement (rien n'est enregistré)
 */
public record NewOrder(
        String number,
        PaymentMethod paymentMethod,
        Customer customer,
        List<OrderLine> lines,
        long deliveryAmount,
        DeliveryAddress delivery,
        boolean smsMarketingConsent,
        UUID idempotencyKey,
        String requestHash,
        String shopName) {

    public NewOrder(
            String number, PaymentMethod paymentMethod, Customer customer, List<OrderLine> lines, long deliveryAmount) {
        this(number, paymentMethod, customer, lines, deliveryAmount, null, false, null, null, null);
    }
}
