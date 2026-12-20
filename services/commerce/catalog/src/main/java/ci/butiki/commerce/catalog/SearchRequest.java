package ci.butiki.commerce.catalog;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Une recherche déjà contrôlée : tout ce qui arrive en SQL est borné et ne contient que des lettres et des chiffres
 * (en plus d'être passé en paramètre).
 *
 * @param words mots de la requête, au plus {@value #MAX_WORDS}
 * @param options filtres de variantes : nom d'option → valeurs acceptées (une des valeurs ; toutes les options)
 */
record SearchRequest(
        List<String> words,
        UUID categoryId,
        Long minPrice,
        Long maxPrice,
        boolean inStock,
        SearchSort sort,
        Map<String, List<String>> options,
        String cursor,
        int limit,
        boolean highlight) {

    static final int MAX_QUERY_LENGTH = 100;
    static final int MAX_WORDS = 8;
    static final int MAX_WORD_LENGTH = 40;
    static final int MAX_OPTIONS = 5;
    static final int MAX_OPTION_LENGTH = 60;
    static final int DEFAULT_LIMIT = 24;
    static final int MAX_LIMIT = 48;
    private static final Pattern NOT_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");

    /** Refus d'une requête : les champs fautifs, pour que le front sache quoi corriger. */
    static final class Invalid extends RuntimeException {
        private final transient List<String> fields;

        Invalid(List<String> fields) {
            super("Recherche invalide : " + fields);
            this.fields = fields;
        }

        List<String> fields() {
            return fields;
        }
    }

    /** Valide les paramètres bruts de l'URL. */
    static SearchRequest of(
            String q,
            String category,
            Long minPrice,
            Long maxPrice,
            Boolean inStock,
            String sort,
            List<String> option,
            String cursor,
            Integer limit,
            Boolean highlight) {
        var invalid = new ArrayList<String>();
        if (q != null && q.length() > MAX_QUERY_LENGTH) {
            invalid.add("q");
        }
        UUID categoryId = null;
        if (category != null && !category.isBlank()) {
            try {
                categoryId = UUID.fromString(category.strip());
            } catch (IllegalArgumentException e) {
                invalid.add("category");
            }
        }
        if (minPrice != null && minPrice < 0) {
            invalid.add("minPrice");
        }
        if (maxPrice != null && (maxPrice < 0 || (minPrice != null && maxPrice < minPrice))) {
            invalid.add("maxPrice");
        }
        SearchSort chosen = null;
        if (sort != null && !sort.isBlank()) {
            chosen = SearchSort.parse(sort).orElse(null);
            if (chosen == null) {
                invalid.add("sort");
            }
        }
        Map<String, List<String>> options = parseOptions(option, invalid);
        if (cursor != null && cursor.length() > 200) {
            invalid.add("cursor");
        }
        if (!invalid.isEmpty()) {
            throw new Invalid(invalid);
        }
        List<String> words = words(q);
        SearchSort effective = chosen == null || (chosen == SearchSort.RELEVANCE && words.isEmpty())
                ? (words.isEmpty() ? SearchSort.NEWEST : SearchSort.RELEVANCE)
                : chosen;
        return new SearchRequest(
                words,
                categoryId,
                minPrice,
                maxPrice,
                Boolean.TRUE.equals(inStock),
                effective,
                options,
                cursor == null || cursor.isBlank() ? null : cursor,
                limit == null ? DEFAULT_LIMIT : Math.clamp(limit, 1, MAX_LIMIT),
                Boolean.TRUE.equals(highlight));
    }

    /** Mots de la requête : lettres et chiffres seulement, en nombre et en longueur bornés. */
    static List<String> words(String q) {
        if (q == null) {
            return List.of();
        }
        return Arrays.stream(NOT_WORD.split(q.strip()))
                .filter(w -> !w.isEmpty())
                .map(w -> w.length() > MAX_WORD_LENGTH ? w.substring(0, MAX_WORD_LENGTH) : w)
                .limit(MAX_WORDS)
                .toList();
    }

    /** « Taille:M » : le premier deux-points sépare le nom de la valeur. */
    private static Map<String, List<String>> parseOptions(List<String> raw, List<String> invalid) {
        Map<String, List<String>> options = new TreeMap<>();
        if (raw == null) {
            return options;
        }
        var parsed = new LinkedHashMap<String, List<String>>();
        for (String entry : raw) {
            int colon = entry == null ? -1 : entry.indexOf(':');
            if (colon <= 0
                    || colon == entry.length() - 1
                    || entry.length() > MAX_OPTION_LENGTH
                    || parsed.size() >= MAX_OPTIONS && !parsed.containsKey(fold(entry.substring(0, colon)))) {
                invalid.add("option");
                return options;
            }
            parsed.computeIfAbsent(fold(entry.substring(0, colon)), k -> new ArrayList<>())
                    .add(fold(entry.substring(colon + 1)));
        }
        options.putAll(parsed);
        return options;
    }

    /** Sans accents ni majuscules, comme {@code catalog.search_text} côté base. */
    static String fold(String text) {
        return Normalizer.normalize(text.strip(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);
    }

    String text() {
        return String.join(" ", words);
    }

    /** « robe:* & wax:* » : chaque mot compte aussi comme début de mot. */
    String prefixes(String suffix) {
        return words.stream()
                .map(w -> w + ":*" + suffix)
                .reduce((a, b) -> a + " & " + b)
                .orElse("");
    }

    /** Empreinte des filtres : un curseur ne sert que pour la recherche qui l'a émis. */
    String fingerprint() {
        return Integer.toHexString((text()
                        + '|'
                        + categoryId
                        + '|'
                        + minPrice
                        + '|'
                        + maxPrice
                        + '|'
                        + inStock
                        + '|'
                        + sort
                        + '|'
                        + options)
                .hashCode());
    }
}
