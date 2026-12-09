package ci.butiki.identity.account;

import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Propriétaire d'une boutique qui vient d'être créée par Commerce.
 *
 * <p>L'opération est idempotente : Commerce peut la rejouer après une erreur réseau sans créer de doublon.
 */
@Service
public class ShopOwnership {

    /** Refus, avec un code stable pour l'API. */
    public enum Refusal {
        /** La boutique a déjà un autre propriétaire. */
        ALREADY_OWNED,
        /** Le compte possède déjà le nombre maximal de boutiques. */
        LIMIT_REACHED
    }

    public static class RefusedException extends RuntimeException {
        private final Refusal refusal;

        RefusedException(Refusal refusal) {
            super(refusal.name());
            this.refusal = refusal;
        }

        public Refusal refusal() {
            return refusal;
        }
    }

    private final ShopMembershipRepository memberships;
    private final AccountRepository accounts;
    private final long maxOwnedShops;

    ShopOwnership(
            ShopMembershipRepository memberships,
            AccountRepository accounts,
            @Value("${butiki.shops.max-owned-per-account:3}") long maxOwnedShops) {
        this.memberships = memberships;
        this.accounts = accounts;
        this.maxOwnedShops = maxOwnedShops;
    }

    /** Fait du compte le propriétaire de la boutique, s'il ne l'est pas déjà. */
    @Transactional
    public void claim(UUID shopId, UUID accountId) {
        Optional<ShopMembership> owner = memberships.findByIdShopIdOrderByCreatedAt(shopId).stream()
                .filter(m -> m.role() == Role.SHOP_OWNER)
                .findFirst();
        if (owner.isPresent()) {
            if (owner.get().accountId().equals(accountId)) {
                return;
            }
            throw new RefusedException(Refusal.ALREADY_OWNED);
        }
        if (!accounts.existsById(accountId)) {
            throw new IllegalArgumentException("Compte inconnu : " + accountId);
        }
        if (memberships.countByIdAccountIdAndRole(accountId, Role.SHOP_OWNER) >= maxOwnedShops) {
            throw new RefusedException(Refusal.LIMIT_REACHED);
        }
        try {
            memberships.saveAndFlush(ShopMembership.owner(shopId, accountId));
        } catch (DataIntegrityViolationException concurrent) {
            // Un autre propriétaire enregistré entre notre lecture et notre écriture (index uq_shop_memberships_owner).
            throw new RefusedException(Refusal.ALREADY_OWNED);
        }
    }
}
