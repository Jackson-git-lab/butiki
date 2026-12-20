package ci.butiki.commerce.orders;

import java.util.Locale;

/** Motifs LIKE de la recherche de clients : le texte saisi est littéral, ses « % » et « _ » ne sont pas des jokers. */
record CustomerSearch(String pattern, String phonePattern) {

    private static final char ESCAPE = '!';
    private static final int MAX_LENGTH = 100;

    /** Sans recherche : tout correspond. */
    static CustomerSearch of(String query) {
        String text = query == null ? "" : query.strip();
        if (text.length() > MAX_LENGTH) {
            text = text.substring(0, MAX_LENGTH);
        }
        if (text.isEmpty()) {
            return new CustomerSearch("%", "%");
        }
        // Un numéro se tape avec espaces, points ou tirets ; il est stocké sans.
        String digits = text.replaceAll("[\\s.\\-()\\u00a0]", "");
        return new CustomerSearch("%" + escape(text.toLowerCase(Locale.ROOT)) + "%", "%" + escape(digits) + "%");
    }

    private static String escape(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            if (c == ESCAPE || c == '%' || c == '_') {
                out.append(ESCAPE);
            }
            out.append(c);
        }
        return out.toString();
    }
}
