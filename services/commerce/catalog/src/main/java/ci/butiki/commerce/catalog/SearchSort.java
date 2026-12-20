package ci.butiki.commerce.catalog;

import java.util.Locale;
import java.util.Optional;

/** Tris de la recherche avancée ; chacun a une clé numérique et l'identifiant pour départager (curseur stable). */
enum SearchSort {
    RELEVANCE("relevance", true),
    NEWEST("newest", true),
    PRICE_ASC("price_asc", false),
    PRICE_DESC("price_desc", true);

    private final String code;
    private final boolean descending;

    SearchSort(String code, boolean descending) {
        this.code = code;
        this.descending = descending;
    }

    String code() {
        return code;
    }

    boolean descending() {
        return descending;
    }

    static Optional<SearchSort> parse(String value) {
        String wanted = value.strip().toLowerCase(Locale.ROOT);
        for (SearchSort sort : values()) {
            if (sort.code.equals(wanted)) {
                return Optional.of(sort);
            }
        }
        return Optional.empty();
    }
}
