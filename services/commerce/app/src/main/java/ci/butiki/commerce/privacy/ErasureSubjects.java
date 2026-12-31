package ci.butiki.commerce.privacy;

import java.util.Optional;
import java.util.UUID;

/** Contacts vérifiés et boutiques possédées d'un compte en cours de suppression, donnés par Identité. */
public interface ErasureSubjects {

    /**
     * Vide si Identité n'exécute plus cette demande : il n'y a rien à faire.
     *
     * @throws SubjectLookup.UnavailableException Identité ne répond pas
     */
    Optional<SubjectLookup.Subject> find(UUID requestId);
}
