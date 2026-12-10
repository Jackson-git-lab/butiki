package ci.butiki.commerce.orders;

import java.util.List;

/** Commande à créer, déjà vérifiée (prix et stock relus dans le catalogue, numéro attribué). */
public record NewOrder(
        String number, PaymentMethod paymentMethod, Customer customer, List<OrderLine> lines, long deliveryAmount) {}
