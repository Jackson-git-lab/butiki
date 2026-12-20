package ci.butiki.commerce.catalog;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/**
 * Position dans les résultats : la clé du tri et l'identifiant du dernier produit rendu. Opaque pour le client ; lié
 * au tri et aux filtres qui l'ont émis (empreinte), pour qu'un curseur ne serve pas à une autre recherche.
 */
record SearchCursor(SearchSort sort, long key, UUID id, String fingerprint) {

    String encode() {
        String raw = sort.code() + "|" + key + "|" + id + "|" + fingerprint;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    /** Vide si le texte n'est pas un curseur émis par cette API. */
    static Optional<SearchCursor> decode(String text) {
        try {
            String raw = new String(Base64.getUrlDecoder().decode(text), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", -1);
            if (parts.length != 4) {
                return Optional.empty();
            }
            return SearchSort.parse(parts[0])
                    .map(sort -> new SearchCursor(sort, Long.parseLong(parts[1]), UUID.fromString(parts[2]), parts[3]));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
