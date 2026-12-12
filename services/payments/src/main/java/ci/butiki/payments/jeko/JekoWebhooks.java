package ci.butiki.payments.jeko;

/** Authentification des appels de Jèko. */
public interface JekoWebhooks {

    /**
     * @param body corps brut reçu, avant toute lecture
     * @param signature valeur de l'en-tête {@code Jeko-Signature}
     * @param secret secret de l'abonnement du marchand concerné : il y en a un par marchand
     */
    boolean verify(byte[] body, String signature, String secret);
}
