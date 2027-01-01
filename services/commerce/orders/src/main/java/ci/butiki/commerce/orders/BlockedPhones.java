package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopContext;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Les numéros bloqués de la boutique courante. Un numéro est toujours comparé au format international. */
@Service
class BlockedPhones {

    private static final int MAX_PAGE_SIZE = 100;

    /** @param created faux si le numéro était déjà bloqué */
    record Blocking(BlockedPhoneResponse block, boolean created) {}

    private final BlockedPhoneRepository blocks;

    BlockedPhones(BlockedPhoneRepository blocks) {
        this.blocks = blocks;
    }

    /** Les derniers bloqués d'abord. */
    @Transactional(readOnly = true)
    public BlockedPhonePage list(int page, int size) {
        Page<BlockedPhone> found = blocks.findAllByOrderByCreatedAtDescIdDesc(
                PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE)));
        return new BlockedPhonePage(
                found.getContent().stream().map(BlockedPhoneResponse::of).toList(),
                found.getNumber(),
                found.getSize(),
                found.getTotalElements(),
                found.getTotalPages());
    }

    /**
     * Bloque le numéro ; le redemander ne change rien.
     *
     * @throws InvalidBlockedPhoneException le numéro n'est pas valable
     */
    @Transactional
    public Blocking block(String raw) {
        String phone = CustomerPhones.normalize(raw).orElseThrow(InvalidBlockedPhoneException::new);
        boolean created = blocks.insert(ShopContext.require(), Ids.next(), phone) > 0;
        BlockedPhone block = blocks.findByPhone(phone).orElseThrow();
        return new Blocking(BlockedPhoneResponse.of(block), created);
    }

    /** Sans effet si le blocage n'existe pas. */
    @Transactional
    public void unblock(UUID id) {
        blocks.deleteBlock(ShopContext.require(), id);
    }

    @Transactional(readOnly = true)
    public boolean isBlocked(String phone) {
        return blocks.existsByPhone(phone);
    }

    @Transactional(readOnly = true)
    public Optional<BlockedPhone> find(String phone) {
        return phone == null ? Optional.empty() : blocks.findByPhone(phone);
    }

    @Transactional(readOnly = true)
    public UUID idOf(String phone) {
        return find(phone).map(BlockedPhone::getId).orElse(null);
    }

    @Transactional(readOnly = true)
    public Instant blockedAt(String phone) {
        return find(phone).map(BlockedPhone::getCreatedAt).orElse(null);
    }

    /** Effacement de la personne : son numéro ne reste pas sur la liste. */
    @Transactional
    public void forget(String phone) {
        if (phone != null) {
            blocks.deletePhone(ShopContext.require(), phone);
        }
    }

    /** Effacement d'une boutique fermée. */
    @Transactional
    public void forgetAll() {
        blocks.deleteShop(ShopContext.require());
    }
}
