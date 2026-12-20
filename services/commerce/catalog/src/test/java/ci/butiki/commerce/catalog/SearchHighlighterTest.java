package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.catalog.SearchHighlighter.TextPart;
import java.util.List;
import org.junit.jupiter.api.Test;

class SearchHighlighterTest {

    @Test
    void marksWordStartsWithoutAccentsOrCase() {
        assertThat(SearchHighlighter.highlight("Attiéké poisson", List.of("ATTIEKE")))
                .containsExactly(new TextPart("Attiéké", true), new TextPart(" poisson", false));
        assertThat(SearchHighlighter.highlight("Robe en wax", List.of("rob", "wa")))
                .containsExactly(
                        new TextPart("Rob", true),
                        new TextPart("e en ", false),
                        new TextPart("wa", true),
                        new TextPart("x", false));
    }

    @Test
    void doesNotMarkTheMiddleOfAWord() {
        assertThat(SearchHighlighter.highlight("Sac en cuir", List.of("ac")))
                .containsExactly(new TextPart("Sac en cuir", false));
    }

    @Test
    void neverReturnsMarkupAsAnythingButText() {
        assertThat(SearchHighlighter.highlight("<b>Robe</b>", List.of("robe")))
                .containsExactly(new TextPart("<b>", false), new TextPart("Robe", true), new TextPart("</b>", false));
    }

    @Test
    void handlesEmptyInput() {
        assertThat(SearchHighlighter.highlight(null, List.of("a"))).isEmpty();
        assertThat(SearchHighlighter.highlight("", List.of("a"))).isEmpty();
        assertThat(SearchHighlighter.highlight("Robe", List.of())).containsExactly(new TextPart("Robe", false));
    }

    @Test
    void joinedPartsRebuildTheText() {
        String text = "Crème éclat — N°5 (édition limitée)";
        var joined = new StringBuilder();
        SearchHighlighter.highlight(text, List.of("creme", "ed", "5")).forEach(p -> joined.append(p.text()));

        assertThat(joined).hasToString(text);
    }
}
