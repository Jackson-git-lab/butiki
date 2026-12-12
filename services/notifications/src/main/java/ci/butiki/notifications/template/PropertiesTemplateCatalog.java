package ci.butiki.notifications.template;

import ci.butiki.notifications.sms.GsmText;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;

/**
 * Gabarits lus dans {@code notifications/messages_fr.properties} et {@code messages_en.properties}. Clés :
 * {@code <gabarit>.sms}, {@code <gabarit>.mail.subject}, {@code <gabarit>.mail.body}. Variables : {@code {{nom}}}.
 *
 * <p>SMS : le texte est translittéré en GSM 7 bits. S'il dépasse 160 caractères, on raccourcit la variable
 * {@code shopName} (suivie de « ... »), jamais un lien. Le démarrage échoue si une clé manque dans l'une des langues.
 */
public class PropertiesTemplateCatalog implements TemplateCatalog {

    static final List<String> LOCALES = List.of("fr", "en");
    static final String DEFAULT_LOCALE = "fr";

    /** Seule variable qu'on accepte de raccourcir pour tenir dans un SMS. */
    static final String TRUNCATABLE = "shopName";

    private static final Pattern VARIABLE = Pattern.compile("\\{\\{(\\w+)}}");
    private static final String ELLIPSIS = "...";

    private final Map<String, Properties> byLocale;

    public PropertiesTemplateCatalog() {
        this("notifications/messages_%s.properties");
    }

    PropertiesTemplateCatalog(String pathPattern) {
        this.byLocale = Map.of(
                "fr", load(pathPattern.formatted("fr")),
                "en", load(pathPattern.formatted("en")));
        checkSameKeys();
    }

    @Override
    public String sms(String template, String locale, Map<String, String> variables) {
        String pattern = lookup(template + ".sms", locale);
        String text = GsmText.toGsm(fill(pattern, variables));
        if (GsmText.length(text) <= GsmText.MAX_LENGTH || !variables.containsKey(TRUNCATABLE)) {
            return text;
        }
        String name = GsmText.toGsm(variables.get(TRUNCATABLE));
        while (GsmText.length(text) > GsmText.MAX_LENGTH && !name.isEmpty()) {
            int excess = GsmText.length(text) - GsmText.MAX_LENGTH;
            int keep = Math.max(0, name.length() - excess - ELLIPSIS.length());
            name = name.substring(0, keep).stripTrailing();
            String shortened = name.isEmpty() ? "" : name + ELLIPSIS;
            text = GsmText.toGsm(fill(pattern, withValue(variables, TRUNCATABLE, shortened)));
        }
        return text;
    }

    @Override
    public Mail mail(String template, String locale, Map<String, String> variables) {
        return new Mail(
                fill(lookup(template + ".mail.subject", locale), variables),
                fill(lookup(template + ".mail.body", locale), variables));
    }

    private String lookup(String key, String locale) {
        String value =
                byLocale.getOrDefault(locale, byLocale.get(DEFAULT_LOCALE)).getProperty(key);
        if (value == null) {
            throw new IllegalArgumentException("Gabarit inconnu : " + key + " (" + locale + ")");
        }
        return value;
    }

    private static Map<String, String> withValue(Map<String, String> variables, String name, String value) {
        var copy = new java.util.HashMap<>(variables);
        copy.put(name, value);
        return copy;
    }

    private static String fill(String pattern, Map<String, String> variables) {
        Matcher matcher = VARIABLE.matcher(pattern);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String value = variables.get(matcher.group(1));
            if (value == null) {
                throw new IllegalArgumentException("Variable manquante : " + matcher.group(1));
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static Properties load(String path) {
        Properties properties = new Properties();
        try (InputStream in = new ClassPathResource(path).getInputStream();
                var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            properties.load(reader);
            return properties;
        } catch (IOException e) {
            throw new IllegalStateException("Gabarits illisibles : " + path, e);
        }
    }

    /** Chaque gabarit existe dans les deux langues : sinon un client recevrait un message vide ou en erreur. */
    private void checkSameKeys() {
        Set<String> fr = byLocale.get("fr").stringPropertyNames();
        Set<String> en = byLocale.get("en").stringPropertyNames();
        Set<String> difference = new HashSet<>(fr);
        difference.addAll(en);
        difference.removeIf(key -> fr.contains(key) && en.contains(key));
        if (!difference.isEmpty()) {
            throw new IllegalStateException(
                    "Gabarits absents d'une des langues (fr, en) : " + new java.util.TreeSet<>(difference));
        }
    }

    /** Les noms de gabarits (sans suffixe) : sert aux tests. */
    public Set<String> templates() {
        Set<String> names = new java.util.TreeSet<>();
        for (String key : byLocale.get("fr").stringPropertyNames()) {
            names.add(key.substring(0, key.indexOf('.')));
        }
        return names;
    }
}
