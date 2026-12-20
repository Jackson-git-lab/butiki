package ci.butiki.commerce.catalog;

/** Bornes d'un fichier d'import : au-delà, il est refusé avant d'être lu en entier. */
final class ImportLimits {

    static final int MAX_BYTES = 2 * 1024 * 1024;
    /** Lignes de produits, en-tête exclu. */
    static final int MAX_ROWS = 2000;

    static final int MAX_COLUMNS = 30;
    static final int MAX_CELL_LENGTH = 5000;
    /** Produits écrits par transaction : assez pour limiter les allers-retours, assez peu pour un retour arrière court. */
    static final int BATCH_SIZE = 100;

    private ImportLimits() {}
}
