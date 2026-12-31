package ci.butiki.notifications;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Réglages du worker ({@code butiki.notifications.*}).
 *
 * @param consumers consommateurs RabbitMQ
 * @param dispatcher répartiteur qui envoie les messages en attente
 * @param recipientHashKey clé de l'empreinte des destinataires (HMAC) ; à remplacer hors développement
 * @param retention durée de conservation des données
 * @param links adresses mises dans les messages
 * @param reducedSms vrai : le client reçoit au plus deux SMS par commande (accusé de réception, puis expédition ou
 *     annulation) et le commerçant n'en reçoit que s'il n'a pas d'e-mail (aucun pour un reversement fait) ; faux : un SMS à
 *     chaque étape
 */
@ConfigurationProperties("butiki.notifications")
public record NotificationsProperties(
        @DefaultValue Consumers consumers,
        @DefaultValue Dispatcher dispatcher,
        @DefaultValue("dev-seulement-a-remplacer") String recipientHashKey,
        @DefaultValue Retention retention,
        @DefaultValue Links links,
        @DefaultValue("true") boolean reducedSms) {

    /**
     * @param tracking lien de suivi court ; {@code {slug}} est l'adresse de la boutique, {@code {code}} le code
     * @param merchantOrders page des commandes du commerçant
     * @param merchantPayments page des paiements du commerçant
     * @param merchantOffers écran des offres du commerçant
     * @param merchantSettings paramètres de la boutique du commerçant
     * @param codeKey clé du code de suivi : la même que {@code butiki.tracking.code-key} de Commerce
     */
    public record Links(
            @DefaultValue("{slug}.butiki.ci/s/{code}") String tracking,
            @DefaultValue("pro.butiki.ci/commandes") String merchantOrders,
            @DefaultValue("pro.butiki.ci/paiements") String merchantPayments,
            @DefaultValue("pro.butiki.ci/#/offres") String merchantOffers,
            @DefaultValue("pro.butiki.ci/parametres") String merchantSettings,
            @DefaultValue("dev-seulement-a-remplacer") String codeKey) {}

    /** @param enabled faux : aucun événement n'est consommé (service lancé sans RabbitMQ) */
    public record Consumers(@DefaultValue("true") boolean enabled) {}

    /**
     * @param enabled faux : aucun message n'est envoyé
     * @param interval délai entre deux passages
     * @param batchSize messages réservés par passage
     * @param lease durée du bail pris sur un message ; passé ce délai un autre répartiteur peut le reprendre
     * @param maxAttempts essais par canal avant le repli ou l'échec
     * @param expireAfter âge au-delà duquel un message n'est plus envoyé
     */
    public record Dispatcher(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("2s") Duration interval,
            @DefaultValue("20") int batchSize,
            @DefaultValue("2m") Duration lease,
            @DefaultValue("5") int maxAttempts,
            @DefaultValue("24h") Duration expireAfter) {}

    /**
     * @param messages messages à l'état final
     * @param processedEvents marques de dédoublonnage
     * @param contacts contacts des commandes et des commerçants
     */
    public record Retention(
            @DefaultValue("90d") Duration messages,
            @DefaultValue("30d") Duration processedEvents,
            @DefaultValue("90d") Duration contacts) {}
}
