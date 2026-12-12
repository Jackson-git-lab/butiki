package ci.butiki.notifications.sms;

import java.text.Normalizer;
import java.util.Map;

/**
 * Texte en alphabet GSM 7 bits : un SMS de 160 caractères est facturé une fois, au-delà il est découpé (et facturé
 * plus). Les caractères hors alphabet sont translittérés (ê → e, ’ → '), et ceux de l'extension (€ [ ] { } \ ~ ^ |)
 * comptent pour deux.
 */
public final class GsmText {

    /** Longueur maximale d'un SMS facturé une fois. */
    public static final int MAX_LENGTH = 160;

    private static final String BASIC = "@£$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡"
            + "ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà";

    private static final String EXTENSION = "^{}\\[~]|€";

    private static final Map<Character, String> REPLACEMENTS = Map.ofEntries(
            Map.entry('’', "'"),
            Map.entry('‘', "'"),
            Map.entry('«', "\""),
            Map.entry('»', "\""),
            Map.entry('“', "\""),
            Map.entry('”', "\""),
            Map.entry('–', "-"),
            Map.entry('—', "-"),
            Map.entry('…', "..."),
            Map.entry(' ', " "),
            Map.entry(' ', " "),
            Map.entry('œ', "oe"),
            Map.entry('Œ', "OE"),
            Map.entry('ç', "c"));

    private GsmText() {}

    /** Remplace chaque caractère hors alphabet GSM par son équivalent (accent retiré, guillemet droit, « ? » sinon). */
    public static String toGsm(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            if (BASIC.indexOf(c) >= 0 || EXTENSION.indexOf(c) >= 0) {
                out.append(c);
            } else if (REPLACEMENTS.containsKey(c)) {
                out.append(REPLACEMENTS.get(c));
            } else {
                out.append(withoutAccent(c));
            }
        }
        return out.toString();
    }

    /** Longueur facturée d'un texte déjà en GSM : les caractères d'extension comptent pour deux. */
    public static int length(String gsmText) {
        int length = 0;
        for (char c : gsmText.toCharArray()) {
            length += EXTENSION.indexOf(c) >= 0 ? 2 : 1;
        }
        return length;
    }

    private static String withoutAccent(char c) {
        String base =
                Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return base.length() == 1 && BASIC.indexOf(base.charAt(0)) >= 0 ? base : "?";
    }
}
