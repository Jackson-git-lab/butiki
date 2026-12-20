package ci.butiki.identity.consent;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AccountConsentRepository extends JpaRepository<AccountConsent, AccountConsentId> {

    List<AccountConsent> findByAccountId(UUID accountId);
}
