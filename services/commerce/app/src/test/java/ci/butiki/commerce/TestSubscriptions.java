package ci.butiki.commerce;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/** Abonnement actif posé directement : les tests qui publient une boutique n'ont pas à passer par un paiement. */
final class TestSubscriptions {

    private TestSubscriptions() {}

    static void activate(JdbcTemplate jdbc, UUID shopId) {
        int changed = jdbc.update("""
                update subscriptions.subscriptions
                set status = 'ACTIVE', current_period_start = now(), current_period_end = now() + interval '30 days',
                    grace_ends_at = null, paused_at = null, next_action_at = now() + interval '30 days'
                where shop_id = ?
                """, shopId);
        if (changed == 0) {
            throw new IllegalStateException("Pas d'abonnement pour la boutique " + shopId);
        }
    }
}
