package ci.butiki.identity.account;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** Les recherches attendent des valeurs déjà normalisées ({@link PhoneNumbers}, {@link Emails}). */
public interface AccountRepository extends JpaRepository<Account, UUID> {

    Optional<Account> findByPhone(String phone);

    Optional<Account> findByEmail(String email);

    boolean existsByPhone(String phone);

    boolean existsByEmail(String email);

    /*
     * @Transactional (en écriture) : sans lui, Spring Data hérite de la lecture seule de SimpleJpaRepository et
     * marque les entités en lecture seule, ce que Hibernate refuse de verrouiller.
     */

    /** Les administrateurs, verrouillés jusqu'à la fin de la transaction (décision sur « le dernier »). */
    @Transactional
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.platformRole = ci.butiki.identity.account.Role.ADMIN order by a.id")
    List<Account> lockAdmins();

    @Transactional
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> lockById(@Param("id") UUID id);
}
