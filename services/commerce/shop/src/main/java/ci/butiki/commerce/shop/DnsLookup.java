package ci.butiki.commerce.shop;

import java.util.List;

/** Résolution DNS, remplaçable dans les tests. */
public interface DnsLookup {

    /**
     * Les valeurs d'un type d'enregistrement ({@code TXT}, {@code CNAME}, {@code A}, {@code AAAA}) ; liste vide s'il
     * n'y en a pas, ou si le nom n'existe pas.
     *
     * @throws Unavailable les résolveurs n'ont pas répondu : on ne sait rien
     */
    List<String> lookup(String name, String type);

    class Unavailable extends RuntimeException {

        public Unavailable(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
