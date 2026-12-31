package ci.butiki.identity.privacy;

import java.util.List;
import java.util.UUID;

/** Réponse de Commerce ({@code commerce.account.erasure-processed}). */
public record ErasureOutcome(
        UUID requestId, UUID accountId, Result result, List<String> reasons, boolean bannedMerchant) {

    public enum Result {
        /** Données effacées : le compte peut être supprimé. */
        DONE,
        /** Une commande est en cours : la connexion est fermée et la demande sera reprise. */
        WAITING,
        /** Une boutique est encore ouverte ou pas effacée : le compte reste utilisable. */
        REFUSED
    }
}
