package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.subscriptions.Plans.Plan;
import ci.butiki.commerce.tenancy.PlanLimits;
import ci.butiki.commerce.tenancy.PublicationGate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Ce que les autres modules demandent à l'abonnement : peut-on publier, et quels sont les plafonds de l'offre. */
@Service
class SubscriptionAccess implements PublicationGate, PlanLimits {

    private final SubscriptionStore store;
    private final Plans plans;

    SubscriptionAccess(SubscriptionStore store, Plans plans) {
        this.store = store;
        this.plans = plans;
    }

    @Override
    public boolean allowsPublication(UUID shopId) {
        return store.find(shopId).map(s -> s.status.allowsPublication()).orElse(false);
    }

    @Override
    public Optional<Limits> forShop(UUID shopId) {
        return store.find(shopId)
                .filter(s -> s.status.hasPaidPlan())
                .flatMap(s -> plans.find(s.planCode))
                .map(SubscriptionAccess::limits);
    }

    private static Limits limits(Plan plan) {
        return new Limits(plan.code(), plan.maxProducts(), plan.maxStaff(), plan.includes(CSV_IMPORT), plan.features());
    }
}
