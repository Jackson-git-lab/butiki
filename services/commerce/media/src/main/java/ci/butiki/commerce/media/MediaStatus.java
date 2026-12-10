package ci.butiki.commerce.media;

public enum MediaStatus {
    /** URL d'envoi donnée, fichier pas encore confirmé. */
    PENDING_UPLOAD,
    /** Fichier reçu, tailles en cours de génération. */
    PROCESSING,
    READY,
    /** Fichier illisible ou refusé. */
    FAILED
}
