package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.ShopCountries;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Paiement en ligne proposé par une boutique : son pays doit être ouvert dans la configuration et son compte de
 * paiement prêt.
 */
@Service
class OnlinePayments {

    private final OnlinePaymentProperties properties;
    private final ShopCountries countries;
    private final OnlinePaymentStatuses statuses;

    OnlinePayments(OnlinePaymentProperties properties, ShopCountries countries, OnlinePaymentStatuses statuses) {
        this.properties = properties;
        this.countries = countries;
        this.statuses = statuses;
    }

    /** Conditions du paiement en ligne de la boutique ; vide s'il n'est pas proposé. */
    Optional<OnlinePaymentProperties.Terms> terms(UUID shopId) {
        // Le statut d'abord : sans compte prêt, inutile de lire le pays de la boutique.
        if (statuses.of(shopId) != OnlinePaymentStatus.READY) {
            return Optional.empty();
        }
        return Optional.ofNullable(properties.online().get(countries.of(shopId)));
    }
}
