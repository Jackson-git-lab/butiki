package ci.butiki.identity.account;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShopMembershipRepository extends JpaRepository<ShopMembership, ShopMembershipId> {

    /** Boutiques d'un compte : lu à la connexion pour choisir la boutique du jeton. */
    List<ShopMembership> findByIdAccountId(UUID accountId);

    /** Équipe d'une boutique. */
    List<ShopMembership> findByIdShopIdOrderByCreatedAt(UUID shopId);

    /** Nombre de boutiques dont le compte est propriétaire. */
    long countByIdAccountIdAndRole(UUID accountId, Role role);
}
