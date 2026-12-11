package ci.butiki.commerce.catalog;

/** Le produit change trop vite pour être réservé (vente flash) : l'appelant peut réessayer tout de suite. */
public class StockBusyException extends RuntimeException {

    public StockBusyException() {
        super("Stock occupé : trop de réservations simultanées");
    }
}
