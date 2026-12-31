package ci.butiki.commerce.subscriptions;

/**
 * Compartiment privé des factures. Pas de suppression : une facture ne se retire jamais, et la clé de Commerce ne
 * sert qu'à écrire et lire.
 */
public interface InvoiceStorage {

    void write(String key, byte[] content);

    /** Contenu d'un PDF rangé. Garage n'est joint que par Commerce : le navigateur ne le voit jamais. */
    byte[] read(String key);
}
