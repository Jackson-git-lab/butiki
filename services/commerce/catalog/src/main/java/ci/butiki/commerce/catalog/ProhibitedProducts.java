package ci.butiki.commerce.catalog;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Mots des produits interdits ({@code contracts/prohibited-products.json}). Un mot ou une expression est cherché en
 * entier, sans tenir compte de la casse, des accents ni d'un pluriel en « s ».
 */
@Component
class ProhibitedProducts {

    private static final String RESOURCE = "/prohibited-products.json";

    record Entry(String category, List<String> words, List<String> countries) {}

    record Referential(String reviewedOn, List<Entry> entries) {}

    /**
     * Un mot trouvé.
     *
     * @param countries pays où il compte ; vide : tous
     */
    record Match(String word, List<String> countries) {

        boolean appliesIn(String country) {
            return countries.isEmpty() || countries.contains(country);
        }
    }

    private record Term(String word, Pattern pattern, List<String> countries) {}

    private final List<Term> terms;

    ProhibitedProducts() {
        this(load());
    }

    ProhibitedProducts(Referential referential) {
        terms = referential.entries().stream()
                .flatMap(entry -> entry.words().stream().map(word -> term(word, entry.countries())))
                .toList();
    }

    /** Les mots présents dans l'un des textes ; les textes absents sont ignorés. */
    List<Match> find(List<String> texts) {
        var normalized = texts.stream()
                .filter(Objects::nonNull)
                .map(ProhibitedProducts::normalize)
                .toList();
        var found = new ArrayList<Match>();
        for (Term term : terms) {
            if (normalized.stream()
                    .anyMatch(text -> term.pattern().matcher(text).find())) {
                found.add(new Match(term.word(), term.countries()));
            }
        }
        return found;
    }

    private static Term term(String word, List<String> countries) {
        var pattern = new StringBuilder("(?<![\\p{L}\\p{N}])");
        String[] parts = normalize(word).split(" ");
        for (int i = 0; i < parts.length; i++) {
            pattern.append(i == 0 ? "" : " ").append(Pattern.quote(parts[i])).append("s?");
        }
        pattern.append("(?![\\p{L}\\p{N}])");
        return new Term(word, Pattern.compile(pattern.toString()), List.copyOf(countries));
    }

    /** Minuscules sans accents, tout le reste réduit à une espace : « Armes-à-feu » devient « armes a feu ». */
    static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .strip();
    }

    static Referential load() {
        try (InputStream in = ProhibitedProducts.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Ressource absente : " + RESOURCE);
            }
            return JsonMapper.builder().build().readValue(in, Referential.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
