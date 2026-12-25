package ci.butiki.identity.account;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShopMembershipRepository extends JpaRepository<ShopMembership, ShopMembershipId> {

    /** Boutiques d'un compte : lu à la connexion pour choisir la boutique du jeton. */
    List<ShopMembership> findByIdAccountId(UUID accountId);

    /**
     * Boutiques d'un compte, verrouillées en partage jusqu'à la fin de la transaction : lu avant d'émettre un jeton,
     * pour qu'un retrait simultané (verrou exclusif) ne laisse pas partir un jeton aux anciens droits.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select m from ShopMembership m where m.id.accountId = :accountId")
    List<ShopMembership> lockByAccountId(@Param("accountId") UUID accountId);

    /** Équipe d'une boutique. */
    List<ShopMembership> findByIdShopIdOrderByCreatedAt(UUID shopId);

    /** Nombre de boutiques dont le compte est propriétaire. */
    long countByIdAccountIdAndRole(UUID accountId, Role role);
}
