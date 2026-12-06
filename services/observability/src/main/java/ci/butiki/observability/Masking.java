package ci.butiki.observability;

import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Masque les données personnelles et les secrets dans un texte de journal, avant qu'il quitte le service.
 *
 * <p>Les règles visent ce qui ne doit jamais être lisible dans les journaux : numéros de téléphone (identifiant des
 * commerçants et des clients), adresses e-mail, jetons et mots de passe. Mieux vaut masquer un peu trop que pas assez.
 */
public final class Masking {

    /** Jeton JWT : trois parties en base64url, la première commence toujours par « eyJ ». */
    private static final Pattern JWT = Pattern.compile("eyJ[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]*");

    private static final Pattern BEARER = Pattern.compile("(?i)(bearer\\s+)[A-Za-z0-9._~+/=-]{8,}");

    /** « password=… », « "token": "…" », « otp: 123456 »… */
    private static final Pattern SECRET_FIELD = Pattern.compile(
            "(?i)(\"?\\b(?:password|passwd|secret|token|access_token|refresh_token|api[_-]?key|authorization|otp|code)\"?\\s*[:=]\\s*\"?)([^\"\\s,;&}]+)");

    private static final Pattern EMAIL =
            Pattern.compile("\\b([A-Za-z0-9._%+-])[A-Za-z0-9._%+-]*(@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})\\b");

    /**
     * Suite de 8 à 15 chiffres, éventuellement précédée de « + » et séparée par des espaces ou des points :
     * « 07 12 34 56 78 », « +225 0712345678 ». Les tirets ne comptent pas, pour épargner les UUID et les dates.
     */
    private static final Pattern PHONE = Pattern.compile("(?<![\\w.+-])\\+?\\d(?:[ \\u00a0.]?\\d){7,14}(?![\\w-])");

    private static final List<Rule> RULES = List.of(
            new Rule(JWT, m -> "[jeton]"),
            new Rule(BEARER, m -> m.group(1) + "[jeton]"),
            new Rule(SECRET_FIELD, m -> m.group(1) + "***"),
            new Rule(EMAIL, m -> m.group(1) + "***" + m.group(2)),
            new Rule(PHONE, Masking::maskPhone));

    private Masking() {}

    public static String mask(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String result = text;
        for (Rule rule : RULES) {
            result = rule.apply(result);
        }
        return result;
    }

    /** On garde les deux derniers chiffres : assez pour qu'un humain reconnaisse un numéro, pas pour le retrouver. */
    private static String maskPhone(Matcher m) {
        String digits = m.group().replaceAll("\\D", "");
        return "***" + digits.substring(digits.length() - 2);
    }

    private record Rule(Pattern pattern, Function<Matcher, String> replacement) {

        String apply(String text) {
            Matcher matcher = pattern.matcher(text);
            if (!matcher.find()) {
                return text;
            }
            StringBuilder out = new StringBuilder();
            do {
                matcher.appendReplacement(out, Matcher.quoteReplacement(replacement.apply(matcher)));
            } while (matcher.find());
            matcher.appendTail(out);
            return out.toString();
        }
    }
}
