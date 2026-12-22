package ci.butiki.commerce.catalog;

import java.util.UUID;

/**
 * Stockage des images d'un import, fourni par le module des médias : mêmes contrôles et mêmes tailles que l'envoi
 * manuel, sans que le catalogue dépende de ce module.
 */
public interface ImageIntake {

    /** Enregistre l'image (octets déjà en mémoire) et la traite ; l'adresse rendue est prête à servir. */
    ProductImage store(UUID shopId, byte[] content);

    /** Image refusée par le module des médias. */
    class Rejected extends RuntimeException {

        private final boolean tooLarge;

        public Rejected(boolean tooLarge) {
            super(tooLarge ? "too-large" : "unsupported", null, false, false);
            this.tooLarge = tooLarge;
        }

        public boolean tooLarge() {
            return tooLarge;
        }
    }
}
