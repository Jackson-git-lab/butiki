package ci.butiki.commerce.catalog;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Surlignage des mots cherchés, sans HTML : le texte est rendu en morceaux, ceux qui correspondent sont marqués. La
 * vitrine les entoure d'une balise de son choix, sans jamais interpréter le texte du commerçant.
 */
final class SearchHighlighter {

    /** @param match ce morceau correspond à un mot cherché */
    record TextPart(String text, boolean match) {}

    private SearchHighlighter() {}

    /**
     * Un mot cherché marque le début des mots du texte qui le commencent (« rob » dans « Robe »), sans tenir compte des
     * accents ni de la casse.
     */
    static List<TextPart> highlight(String text, List<String> words) {
        if (text == null || text.isEmpty()) {
            return List.of();
        }
        String folded = fold(text);
        boolean[] marked = new boolean[text.length()];
        for (String word : words) {
            String wanted = SearchRequest.fold(word);
            if (wanted.isEmpty()) {
                continue;
            }
            for (int i = 0; i + wanted.length() <= folded.length(); i++) {
                boolean wordStart = i == 0 || !Character.isLetterOrDigit(folded.charAt(i - 1));
                if (wordStart && folded.startsWith(wanted, i)) {
                    for (int j = i; j < i + wanted.length(); j++) {
                        marked[j] = true;
                    }
                }
            }
        }
        var fragments = new ArrayList<TextPart>();
        int start = 0;
        for (int i = 1; i <= text.length(); i++) {
            if (i == text.length() || marked[i] != marked[start]) {
                fragments.add(new TextPart(text.substring(start, i), marked[start]));
                start = i;
            }
        }
        return fragments;
    }

    /** Même longueur que le texte : une lettre accentuée devient sa lettre de base, en minuscule. */
    private static String fold(String text) {
        var out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            String decomposed = Normalizer.normalize(String.valueOf(text.charAt(i)), Normalizer.Form.NFD);
            out.append(decomposed.isEmpty() ? ' ' : decomposed.substring(0, 1).toLowerCase(Locale.ROOT));
        }
        return out.toString();
    }
}
