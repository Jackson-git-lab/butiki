package ci.butiki.security;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Réglages qu'un service vérifie avant de démarrer avec le profil {@code prod} ({@code butiki.production.*}). Chaque
 * service les déclare dans son {@code application.yaml} : nom de la variable d'environnement → valeur lue.
 *
 * @param secrets clés et jetons : obligatoires, {@value #MIN_SECRET_LENGTH} caractères au moins, jamais l'exemple
 * @param passwords mots de passe : obligatoires, jamais l'exemple
 * @param optional secrets d'un prestataire : peuvent rester vides, jamais l'exemple
 * @param aesKeys clés AES en base64 : jamais la clé nulle (une version absente reste vide)
 * @param developmentOnly réglages refusés quand ils valent {@code journal} ou {@code true}
 */
record ProductionSettings(
        @DefaultValue Map<String, String> secrets,
        @DefaultValue Map<String, String> passwords,
        @DefaultValue Map<String, String> optional,
        @DefaultValue Map<String, String> aesKeys,
        @DefaultValue Map<String, String> developmentOnly) {

    static final int MIN_SECRET_LENGTH = 32;

    private static final Set<String> EXAMPLES =
            Set.of("butiki-dev", "valkey-dev", "rabbitmq-dev", "whsec_sim_butiki_ci");

    /** Tout ce qui bloque le démarrage, sans jamais citer une valeur. */
    List<String> problems() {
        List<String> problems = new ArrayList<>();
        secrets.forEach((name, value) -> {
            String secret = value.strip();
            if (secret.isEmpty()) {
                problems.add(name + " : manquante");
            } else if (isExample(secret) || secret.chars().distinct().count() == 1) {
                problems.add(name + " : valeur d'exemple");
            } else if (secret.length() < MIN_SECRET_LENGTH) {
                problems.add(name + " : trop courte (" + MIN_SECRET_LENGTH + " caractères au moins)");
            }
        });
        passwords.forEach((name, value) -> {
            if (value.isBlank()) {
                problems.add(name + " : manquant");
            } else if (isExample(value.strip())) {
                problems.add(name + " : valeur d'exemple");
            }
        });
        optional.forEach((name, value) -> {
            if (isExample(value.strip())) {
                problems.add(name + " : valeur d'exemple");
            }
        });
        aesKeys.forEach((name, value) -> {
            if (!value.isBlank() && isNullKey(value.strip())) {
                problems.add(name + " : clé nulle ou base64 invalide");
            }
        });
        developmentOnly.forEach((name, value) -> {
            String setting = value.strip();
            if (setting.equalsIgnoreCase("journal") || setting.equalsIgnoreCase("true")) {
                problems.add(name + "=" + setting + " : réservé au développement");
            }
        });
        return problems.stream().sorted().toList();
    }

    private static boolean isExample(String value) {
        return EXAMPLES.contains(value) || value.contains("dev-seulement");
    }

    private static boolean isNullKey(String encoded) {
        try {
            for (byte b : Base64.getDecoder().decode(encoded)) {
                if (b != 0) {
                    return false;
                }
            }
            return true;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }
}
