package ci.butiki.identity.account;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Les recherches attendent des valeurs déjà normalisées ({@link PhoneNumbers}, {@link Emails}). */
public interface AccountRepository extends JpaRepository<Account, UUID> {

    Optional<Account> findByPhone(String phone);

    Optional<Account> findByEmail(String email);

    boolean existsByPhone(String phone);

    boolean existsByEmail(String email);
}
