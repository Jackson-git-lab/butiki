package ci.butiki.payments.account;

import ci.butiki.payments.jeko.ApiCredentials;
import ci.butiki.payments.jeko.MerchantKey;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Comptes Jèko de Butiki : clé, magasin et secret de webhook de chaque pays, lus de la configuration. Séparé de
 * {@link MerchantKeys} : la clé d'un commerçant ne doit jamais encaisser un abonnement, ni celle de Butiki une
 * commande.
 *
 * <p>Un pays sans secret n'a pas de compte. Hors développement, un pays à moitié configuré empêche le démarrage.
 */
@Component
public class PlatformAccounts {

    /** Boîte de réception des webhooks du compte de Butiki, qui n'appartient à aucune boutique. */
    public static final UUID INBOX_SHOP = new UUID(0, 0);

    private static final Pattern COUNTRY = Pattern.compile("[A-Z]{2}");

    private final PlatformProperties properties;

    /**
     * @param simulator faux Jèko : les comptes incomplets sont tolérés, seul de quoi encaisser est exigé
     * @throws IllegalStateException si un pays est mal renseigné
     */
    PlatformAccounts(
            PlatformProperties properties, @Value("${butiki.payments.jeko.simulator:false}") boolean simulator) {
        this.properties = properties;
        properties.platform().forEach((country, account) -> {
            if (!COUNTRY.matcher(country).matches()) {
                throw new IllegalStateException("butiki.payments.platform." + country + " : code pays attendu");
            }
            if (account.absent()) {
                return;
            }
            String expected = Currency.getInstance(Locale.of("", country)).getCurrencyCode();
            if (!account.currency().isBlank() && !expected.equals(account.currency())) {
                throw new IllegalStateException(
                        "butiki.payments.platform." + country + ".currency doit être " + expected);
            }
            boolean acceptable = simulator ? account.canCollect() : account.complete();
            if (!acceptable) {
                throw new IllegalStateException("butiki.payments.platform." + country
                        + " : configuration incomplète (api-key-id, api-key, store-id, webhook-secret, payout-number,"
                        + " currency, max-collection-rate-bps, max-payout-rate-bps)");
            }
        });
    }

    /**
     * @param currency devise encaissée
     * @param key clé et magasin de Butiki
     * @param maxCollectionRateBps plus haut taux d'encaissement accepté
     * @param maxPayoutRateBps plus haut taux de virement accepté
     */
    public record Platform(
            String country, String currency, MerchantKey key, int maxCollectionRateBps, int maxPayoutRateBps) {}

    /** Vide si le pays n'a pas de compte : il ne peut pas payer d'abonnement en ligne. */
    public Optional<Platform> find(String country) {
        return Optional.ofNullable(country)
                .map(properties.platform()::get)
                .filter(account -> !account.absent() && account.canCollect())
                .map(account -> new Platform(
                        country,
                        account.currency(),
                        new MerchantKey(new ApiCredentials(account.apiKeyId(), account.apiKey()), account.storeId()),
                        account.maxCollectionRateBps(),
                        account.maxPayoutRateBps()));
    }

    /** Secret de signature des webhooks de ce pays ; vide si le pays n'a pas de compte. */
    public Optional<String> webhookSecret(String country) {
        return Optional.ofNullable(country)
                .map(properties.platform()::get)
                .filter(account -> !account.webhookSecret().isBlank())
                .map(PlatformProperties.Account::webhookSecret);
    }

    /** Numéro Wave de Butiki, seule destination du virement quotidien ; vide s'il n'est pas renseigné. */
    public Optional<String> payoutNumber(String country) {
        return Optional.ofNullable(country)
                .map(properties.platform()::get)
                .filter(account -> !account.absent()
                        && account.canCollect()
                        && !account.payoutNumber().isBlank())
                .map(PlatformProperties.Account::payoutNumber);
    }

    /** Pays dont le compte peut encaisser, donc a un relevé à rapprocher. */
    public List<String> countries() {
        return properties.platform().keySet().stream()
                .filter(country -> find(country).isPresent())
                .sorted()
                .toList();
    }

    /** Pays dont le compte peut encaisser et reverser. */
    public List<String> payoutCountries() {
        return properties.platform().keySet().stream()
                .filter(country ->
                        find(country).isPresent() && payoutNumber(country).isPresent())
                .sorted()
                .toList();
    }
}
