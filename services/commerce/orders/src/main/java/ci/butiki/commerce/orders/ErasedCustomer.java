package ci.butiki.commerce.orders;

/**
 * Valeurs mises à la place de l'identité d'un client effacé dans les commandes, qu'on garde pour la comptabilité.
 * L'indicatif +999 n'est attribué à aucun pays : ce téléphone ne désigne personne, et respecte le format attendu.
 */
public final class ErasedCustomer {

    public static final String PHONE = "+99900000000";

    private ErasedCustomer() {}

    /** Vrai si le téléphone est celui d'un client effacé. */
    public static boolean isErased(String phone) {
        return PHONE.equals(phone);
    }
}
