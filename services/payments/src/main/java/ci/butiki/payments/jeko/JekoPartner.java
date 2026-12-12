package ci.butiki.payments.jeko;

import java.net.URI;
import java.util.List;

/** Appels faits avec la clé société de Butiki (Service Provider) : ils inscrivent le commerçant, sans déplacer d'argent. */
public interface JekoPartner {

    /** @throws PhoneAlreadyInUseException si le numéro a déjà un compte Jèko */
    Business onboard(BusinessOnboarding request);

    /** Clé plateforme du marchand ; le secret n'est donné qu'une fois, à chiffrer aussitôt. */
    ApiKey createPlatformKey(String businessId);

    void assignFeeCatalog(String businessId, String feeCatalogId);

    /** Abonne une adresse aux webhooks du magasin dédié ; un seul abonnement actif par marchand. */
    WebhookSubscription subscribeWebhooks(String businessId, URI url);

    /** Abonnements actifs d'un marchand ; Jèko n'en redonne jamais le secret. */
    List<String> webhookSubscriptionIds(String businessId);

    /** Sans effet si l'abonnement n'existe déjà plus. */
    void deleteWebhookSubscription(String businessId, String subscriptionId);

    /** Villes et communes reconnues par Jèko pour l'activité d'un commerçant. */
    List<City> cities();

    /** Catégories et activités reconnues par Jèko. */
    List<ActivityCategory> activityCategories();

    Compliance startCompliance(String businessId, ComplianceType type, URI callback);

    Compliance compliance(String id);
}
