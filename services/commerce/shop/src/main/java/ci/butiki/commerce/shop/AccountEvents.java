package ci.butiki.commerce.shop;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Événements qui concernent un compte et aucune boutique : écrits dans l'outbox des boutiques, avec l'UUID nul comme
 * boutique (docs/evenements.md).
 */
@Service
public class AccountEvents {

    private static final UUID NO_SHOP = new UUID(0, 0);

    private final ShopOutbox outbox;
    private final Clock clock;

    AccountEvents(ShopOutbox outbox, Clock clock) {
        this.outbox = outbox;
        this.clock = clock;
    }

    public void publish(String type, Map<String, ?> data) {
        outbox.publish(NO_SHOP, type, data, clock.instant());
    }
}
