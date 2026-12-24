package ci.butiki.identity.sms;

/**
 * Envoi d'un SMS. Le service ne connaît que cette interface : l'opérateur (Orange en production, journal en
 * développement, aucun) se choisit par configuration ({@code butiki.sms.provider}).
 */
public interface SmsSender {

    /**
     * @param phone numéro au format E.164
     * @param text texte en alphabet GSM 7 bits, 160 caractères au plus (un seul SMS facturé)
     */
    void send(String phone, String text);

    /** Faux quand aucun fournisseur n'est branché : la connexion par téléphone est alors fermée. */
    default boolean available() {
        return true;
    }
}
