package ci.butiki.jekosim;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Le magasin de Butiki : un marchand déjà vérifié, avec une clé et un abonnement aux webhooks connus d'avance. Les
 * abonnements des commerçants y sont encaissés, comme sur le vrai compte de Butiki.
 */
@Component
class ButikiStore {

    private static final String NAME = "Butiki";

    private final SimState state;
    private final SimProperties properties;

    ButikiStore(SimState state, SimProperties properties) {
        this.state = state;
        this.properties = properties;
    }

    @EventListener(ApplicationReadyEvent.class)
    void onStart() {
        create();
    }

    /** Sans effet si le magasin existe déjà ou si le simulateur n'en veut pas. */
    void create() {
        var platform = properties.platform();
        if (platform == null || !platform.enabled()) {
            return;
        }
        synchronized (state) {
            if (state.businesses.containsKey(platform.businessId())) {
                return;
            }
            var business = new SimState.Business(platform.businessId(), platform.storeId(), NAME, NAME, "+0000000000");
            business.kycSucceeded = true;
            state.businesses.put(business.id, business);
            state.apiKeys.put(platform.keyId(), new SimState.ApiKey(platform.keyId(), platform.key(), business.id));
            state.subscriptions.put(
                    business.id,
                    new SimState.Subscription(
                            SimState.id(),
                            business.id,
                            platform.webhookUrl(),
                            NAME,
                            null,
                            platform.webhookSecret(),
                            SimState.now()));
        }
    }
}
