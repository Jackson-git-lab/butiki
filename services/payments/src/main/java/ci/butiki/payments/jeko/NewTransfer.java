package ci.butiki.payments.jeko;

/** Transfert du magasin du marchand vers un de ses contacts ; la référence empêche de l'envoyer deux fois. */
public record NewTransfer(String reference, String contactId, Money amount, String description) {}
