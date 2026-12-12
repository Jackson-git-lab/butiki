package ci.butiki.notifications.sms;

import ci.butiki.notifications.Countries;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Choisit le fournisseur SMS d'un numéro : numéro E.164 → pays (libphonenumber) → {@code butiki.sms.routes.<pays>},
 * sinon {@code butiki.sms.default}. {@code none} : pas de SMS pour ce pays (repli par e-mail, sinon message ignoré).
 *
 * <p>La configuration est vérifiée à la création : une route vers un fournisseur absent (désactivé) ou un nom
 * d'expéditeur invalide empêche le démarrage plutôt que de faire échouer chaque envoi.
 */
public class SmsRouter {

    static final String NONE = "none";

    private static final Pattern SENDER_NAME = Pattern.compile("[A-Za-z0-9]{1,11}");

    private final Map<String, SmsSender> senders;
    private final Map<String, String> routes;
    private final String defaultProvider;
    private final String senderName;

    public SmsRouter(List<SmsSender> available, Map<String, String> routes, String defaultProvider, String senderName) {
        this.senders = Map.copyOf(available.stream().collect(Collectors.toMap(SmsSender::provider, sender -> sender)));
        this.routes = Map.copyOf(routes);
        this.defaultProvider = defaultProvider;
        this.senderName = senderName;
        checkProvider("butiki.sms.default", defaultProvider);
        routes.forEach((country, provider) -> {
            if (!Countries.covers(country)) {
                throw new IllegalStateException("butiki.sms.routes : pays inconnu « " + country + " »");
            }
            checkProvider("butiki.sms.routes." + country, provider);
        });
        if (!SENDER_NAME.matcher(senderName).matches()) {
            throw new IllegalStateException(
                    "butiki.sms.sender-name : alphanumérique, 11 caractères au plus (« " + senderName + " »)");
        }
    }

    private void checkProvider(String property, String provider) {
        if (!NONE.equals(provider) && !senders.containsKey(provider)) {
            throw new IllegalStateException(property + " vise le fournisseur « " + provider
                    + " », absent ou désactivé (disponibles : " + senders.keySet() + ")");
        }
    }

    /** Fournisseur du numéro ; vide si ce pays n'a pas de SMS ({@code none}). */
    public Optional<SmsSender> route(String e164) {
        String provider = Countries.regionOf(e164).map(routes::get).orElse(defaultProvider);
        return NONE.equals(provider) ? Optional.empty() : Optional.of(senders.get(provider));
    }

    public String senderName() {
        return senderName;
    }
}
