package ci.butiki.notifications;

/**
 * Résultat d'un envoi, rendu par les adaptateurs SMS et e-mail (ils ne lèvent pas d'exception pour un échec attendu).
 *
 * @param status issue de l'envoi
 * @param providerMessageId identifiant du message chez le fournisseur, s'il en a donné un
 * @param error code court de l'échec (« http-503 », « timeout »…), sans donnée personnelle
 * @param counted faux si l'essai ne doit pas compter (circuit ouvert, débit dépassé : rien n'est parti)
 */
public record SendResult(Status status, String providerMessageId, String error, boolean counted) {

    public enum Status {
        SENT,
        /** Échec qui peut passer : délai dépassé, erreur 5xx, 429. On réessaie plus tard. */
        TRANSIENT,
        /** Échec définitif (numéro invalide) : inutile de réessayer sur ce canal. */
        PERMANENT
    }

    public static SendResult sent(String providerMessageId) {
        return new SendResult(Status.SENT, providerMessageId, null, true);
    }

    public static SendResult transientFailure(String error) {
        return new SendResult(Status.TRANSIENT, null, error, true);
    }

    /** Rien n'est parti (circuit ouvert, débit dépassé) : le message est replanifié sans compter l'essai. */
    public static SendResult unavailable(String error) {
        return new SendResult(Status.TRANSIENT, null, error, false);
    }

    public static SendResult permanentFailure(String error) {
        return new SendResult(Status.PERMANENT, null, error, true);
    }
}
