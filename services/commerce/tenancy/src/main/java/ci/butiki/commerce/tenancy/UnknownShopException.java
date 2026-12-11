package ci.butiki.commerce.tenancy;

import java.util.UUID;

/** La boutique demandée n'existe pas : aucune valeur par défaut ne la remplace. */
public class UnknownShopException extends IllegalStateException {

    public UnknownShopException(UUID shopId) {
        super("Boutique inconnue : " + shopId);
    }
}
