package ci.butiki.commerce.catalog;

import java.math.BigDecimal;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Lit un prix saisi dans un tableur (« 15000 », « 15 000 », « 1.500,50 », « 12,5 ») et le rend en unités mineures de
 * la devise de la boutique : le nombre de décimales est celui de la devise (exposant du pays). Les séparateurs « , » et « . »
 * sont acceptés comme décimale ou comme séparateur de milliers, d'après leur position.
 */
final class ImportPrices {

    /** Raisons d'un prix refusé, devenues le code de l'erreur de la ligne. */
    enum Problem {
        INVALID_NUMBER("invalid-number", "Prix illisible : un nombre est attendu"),
        NEGATIVE("not-positive", "Le prix doit être supérieur à zéro"),
        TOO_MANY_DECIMALS("too-many-decimals", "Trop de décimales pour la devise de la boutique"),
        TOO_LARGE("too-large", "Prix trop élevé");

        final String code;
        final String message;

        Problem(String code, String message) {
            this.code = code;
            this.message = message;
        }
    }

    static final class PriceException extends Exception {

        private final Problem problem;

        PriceException(Problem problem) {
            super(problem.code, null, false, false);
            this.problem = problem;
        }

        Problem problem() {
            return problem;
        }
    }

    private static final Pattern NUMBER = Pattern.compile("^(-?)(\\d[\\d.,]*)([A-Za-z]{0,4})\\.?$");
    private static final Set<String> SUFFIXES =
            Set.of("", "F", "FCFA", "CFA", "XOF", "XAF", "GNF", "GMD", "SLE", "UGX", "D");

    private ImportPrices() {}

    static long parse(String raw, int fractionDigits) throws PriceException {
        String text = raw.replaceAll("[\\s\\u00A0\\u202F']", "");
        var matcher = NUMBER.matcher(text);
        if (!matcher.matches() || !SUFFIXES.contains(matcher.group(3).toUpperCase(java.util.Locale.ROOT))) {
            throw new PriceException(Problem.INVALID_NUMBER);
        }
        if (!matcher.group(1).isEmpty()) {
            throw new PriceException(Problem.NEGATIVE);
        }
        BigDecimal amount = new BigDecimal(plainNumber(matcher.group(2), fractionDigits));
        BigDecimal minor = amount.movePointRight(fractionDigits);
        if (minor.stripTrailingZeros().scale() > 0) {
            throw new PriceException(Problem.TOO_MANY_DECIMALS);
        }
        if (minor.signum() <= 0) {
            throw new PriceException(Problem.NEGATIVE);
        }
        if (minor.compareTo(BigDecimal.valueOf(ProductRequest.MAX_AMOUNT)) > 0) {
            throw new PriceException(Problem.TOO_LARGE);
        }
        return minor.longValueExact();
    }

    /** Le nombre sans séparateur de milliers, avec « . » comme décimale. */
    private static String plainNumber(String digits, int fractionDigits) throws PriceException {
        int lastDot = digits.lastIndexOf('.');
        int lastComma = digits.lastIndexOf(',');
        if (lastDot >= 0 && lastComma >= 0) {
            // Les deux : le dernier est la décimale, l'autre sépare les milliers.
            char decimal = lastDot > lastComma ? '.' : ',';
            char thousands = decimal == '.' ? ',' : '.';
            int split = Math.max(lastDot, lastComma);
            return groupedInteger(digits.substring(0, split), thousands) + "." + fraction(digits.substring(split + 1));
        }
        if (lastDot < 0 && lastComma < 0) {
            return digits;
        }
        char separator = lastDot >= 0 ? '.' : ',';
        int count = (int) digits.chars().filter(c -> c == separator).count();
        if (count > 1) {
            return groupedInteger(digits, separator);
        }
        int at = digits.indexOf(separator);
        String before = digits.substring(0, at);
        String after = digits.substring(at + 1);
        boolean thousands = after.length() == 3 && fractionDigits != 3 && before.length() <= 3 && !before.isEmpty();
        if (thousands) {
            return before + after;
        }
        return before + "." + fraction(after);
    }

    private static String groupedInteger(String text, char separator) throws PriceException {
        String[] groups = text.split(java.util.regex.Pattern.quote(String.valueOf(separator)), -1);
        if (groups[0].isEmpty() || groups[0].length() > 3 || !groups[0].chars().allMatch(Character::isDigit)) {
            throw new PriceException(Problem.INVALID_NUMBER);
        }
        for (int i = 1; i < groups.length; i++) {
            if (groups[i].length() != 3 || !groups[i].chars().allMatch(Character::isDigit)) {
                throw new PriceException(Problem.INVALID_NUMBER);
            }
        }
        return String.join("", groups);
    }

    private static String fraction(String digits) throws PriceException {
        if (digits.isEmpty() || !digits.chars().allMatch(Character::isDigit)) {
            throw new PriceException(Problem.INVALID_NUMBER);
        }
        return digits;
    }
}
