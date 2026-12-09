package ci.butiki.commerce.tenancy;

/** Accès à une table de boutique sans boutique courante : une erreur de programmation, jamais un cas normal. */
public class NoShopSelectedException extends IllegalStateException {

    public NoShopSelectedException() {
        super("Aucune boutique courante : utiliser ShopContext.run(shopId, …) ou une route /shops/{shopId}/…");
    }
}
