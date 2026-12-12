package ci.butiki.payments.jeko;

/**
 * Abonnement aux webhooks d'un marchand.
 *
 * @param secret clé de signature de ses webhooks, donnée une seule fois : à chiffrer aussitôt
 */
public record WebhookSubscription(String id, String secret) {

    @Override
    public String toString() {
        return "WebhookSubscription[id=" + id + "]";
    }
}
