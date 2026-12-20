package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SearchRequestTest {

    private static SearchRequest of(String q, String sort, List<String> options) {
        return SearchRequest.of(q, null, null, null, null, sort, options, null, null, null);
    }

    @Test
    void keepsOnlyLettersAndDigitsAndBoundsTheWords() {
        assertThat(SearchRequest.words("  Robe, en  wax!! ")).containsExactly("Robe", "en", "wax");
        assertThat(SearchRequest.words("'; DROP TABLE x; --")).containsExactly("DROP", "TABLE", "x");
        assertThat(SearchRequest.words("a b c d e f g h i j")).hasSize(SearchRequest.MAX_WORDS);
        assertThat(SearchRequest.words("x".repeat(500)).getFirst()).hasSize(SearchRequest.MAX_WORD_LENGTH);
        assertThat(SearchRequest.words(null)).isEmpty();
        assertThat(SearchRequest.words("!!! ???")).isEmpty();
    }

    @Test
    void buildsPrefixQueriesFromWordsOnly() {
        var request = of("robe wax", null, null);

        assertThat(request.prefixes("")).isEqualTo("robe:* & wax:*");
        assertThat(request.prefixes("A")).isEqualTo("robe:*A & wax:*A");
    }

    @Test
    void sortDefaultsToRelevanceWithTextAndNewestWithout() {
        assertThat(of("robe", null, null).sort()).isEqualTo(SearchSort.RELEVANCE);
        assertThat(of(null, null, null).sort()).isEqualTo(SearchSort.NEWEST);
        assertThat(of(null, "relevance", null).sort()).isEqualTo(SearchSort.NEWEST);
        assertThat(of("robe", "PRICE_ASC", null).sort()).isEqualTo(SearchSort.PRICE_ASC);
    }

    @Test
    void rejectsInvalidParametersAndNamesThem() {
        assertThatThrownBy(() -> of("a".repeat(101), null, null))
                .isInstanceOfSatisfying(
                        SearchRequest.Invalid.class, e -> assertThat(e.fields()).containsExactly("q"));
        assertThatThrownBy(() -> of("robe", "hasard", null))
                .isInstanceOfSatisfying(
                        SearchRequest.Invalid.class, e -> assertThat(e.fields()).containsExactly("sort"));
        assertThatThrownBy(() -> SearchRequest.of(null, "x", -1L, 5L, null, null, null, null, null, null))
                .isInstanceOfSatisfying(
                        SearchRequest.Invalid.class,
                        e -> assertThat(e.fields()).containsExactlyInAnyOrder("category", "minPrice"));
        assertThatThrownBy(() -> SearchRequest.of(null, null, 10L, 5L, null, null, null, null, null, null))
                .isInstanceOfSatisfying(
                        SearchRequest.Invalid.class, e -> assertThat(e.fields()).containsExactly("maxPrice"));
    }

    @Test
    void clampsTheLimit() {
        assertThat(SearchRequest.of(null, null, null, null, null, null, null, null, 1000, null)
                        .limit())
                .isEqualTo(SearchRequest.MAX_LIMIT);
        assertThat(SearchRequest.of(null, null, null, null, null, null, null, null, 0, null)
                        .limit())
                .isEqualTo(1);
        assertThat(of(null, null, null).limit()).isEqualTo(SearchRequest.DEFAULT_LIMIT);
    }

    @Test
    void parsesOptionsByNameWithoutAccentsOrCase() {
        var request = of(null, null, List.of("Taille:M", "taille:L", "Couléur:Rouge"));

        assertThat(request.options()).containsOnlyKeys("taille", "couleur");
        assertThat(request.options().get("taille")).containsExactly("m", "l");
    }

    @Test
    void rejectsMalformedOrTooManyOptions() {
        for (List<String> bad : List.of(
                List.of("Taille"),
                List.of(":M"),
                List.of("Taille:"),
                List.of("a".repeat(61) + ":b"),
                List.of("a:1", "b:1", "c:1", "d:1", "e:1", "f:1"))) {
            assertThatThrownBy(() -> of(null, null, bad)).as(bad.toString()).isInstanceOf(SearchRequest.Invalid.class);
        }
    }

    @Test
    void theFingerprintChangesWithEveryFilterButNotWithTheLimit() {
        var base = of("robe", null, null);

        assertThat(of("robe", null, null).fingerprint()).isEqualTo(base.fingerprint());
        assertThat(of("robes", null, null).fingerprint()).isNotEqualTo(base.fingerprint());
        assertThat(of("robe", "price_asc", null).fingerprint()).isNotEqualTo(base.fingerprint());
        assertThat(SearchRequest.of(
                                "robe", UUID.randomUUID().toString(), null, null, null, null, null, null, null, null)
                        .fingerprint())
                .isNotEqualTo(base.fingerprint());
        assertThat(SearchRequest.of("robe", null, null, null, null, null, null, null, 5, true)
                        .fingerprint())
                .isEqualTo(base.fingerprint());
    }
}
