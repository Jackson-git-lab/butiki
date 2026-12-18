package ci.butiki.commerce.subscriptions;

import java.net.URI;
import java.time.Duration;

/**
 * Compartiment privé des factures. Pas de suppression : une facture ne se retire jamais, et la clé de Commerce ne
 * sert qu'à écrire et lire.
 */
public interface InvoiceStorage {

    void write(String key, byte[] content);

    /** URL signée de lecture, valable {@code ttl}, qui force le téléchargement sous {@code fileName}. */
    URI presignDownload(String key, String fileName, Duration ttl);
}
