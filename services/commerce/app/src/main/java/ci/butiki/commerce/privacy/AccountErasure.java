package ci.butiki.commerce.privacy;

import ci.butiki.commerce.orders.SubjectErasure;
import ci.butiki.commerce.shop.AccountEvents;
import ci.butiki.commerce.shop.OwnedShops;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * La part de Commerce dans la suppression d'un compte : efface l'identité de la personne, puis répond à Identité. Ne
 * garde aucun état : redemandée, elle refait le travail et rend le même résultat. La réponse n'est écrite qu'une fois
 * les effacements validés : une panne avant elle fait recommencer.
 */
@Service
class AccountErasure {

    static final String PROCESSED_EVENT = "commerce.account.erasure-processed";

    private final ErasureSubjects subjects;
    private final OwnedShops shops;
    private final SubjectErasure orders;
    private final AccountEvents events;

    AccountErasure(ErasureSubjects subjects, OwnedShops shops, SubjectErasure orders, AccountEvents events) {
        this.subjects = subjects;
        this.shops = shops;
        this.orders = orders;
        this.events = events;
    }

    void process(UUID requestId, UUID accountId) {
        SubjectLookup.Subject subject = subjects.find(requestId).orElse(null);
        if (subject == null || !subject.accountId().equals(accountId)) {
            return;
        }
        Set<String> reasons = new LinkedHashSet<>();
        boolean banned = false;
        for (UUID shopId : subject.ownedShopIds()) {
            OwnedShops.ClosureState state = shops.closureOf(shopId, accountId).orElse(null);
            if (state == null) {
                continue;
            }
            banned |= state.banned();
            if (!state.closed()) {
                reasons.add("shop-open");
            } else if (!state.purged()) {
                reasons.add("shop-not-purged");
            }
        }
        if (!reasons.isEmpty()) {
            reply(requestId, accountId, "REFUSED", List.copyOf(reasons), banned);
        } else if (orders.erase(accountId, subject.phone(), subject.email())) {
            reply(requestId, accountId, "DONE", List.of(), banned);
        } else {
            reply(requestId, accountId, "WAITING", List.of("orders-in-progress"), banned);
        }
    }

    private void reply(UUID requestId, UUID accountId, String outcome, List<String> reasons, boolean banned) {
        events.publish(
                PROCESSED_EVENT,
                Map.of(
                        "requestId", requestId.toString(),
                        "accountId", accountId.toString(),
                        "outcome", outcome,
                        "reasons", reasons,
                        "bannedMerchant", banned));
    }
}
