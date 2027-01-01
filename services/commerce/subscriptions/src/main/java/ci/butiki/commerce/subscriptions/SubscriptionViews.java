package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.subscriptions.SubscriptionRejectedException.Reason;
import ci.butiki.commerce.tenancy.CatalogUsage;
import ci.butiki.commerce.tenancy.PlanLimits;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lecture de l'abonnement de la boutique courante, dans une transaction pour que la Row-Level Security s'applique. */
@Service
class SubscriptionViews {

    private final Subscriptions subscriptions;
    private final Plans plans;
    private final Charges charges;
    private final CatalogUsage catalog;
    private final PlanLimits limits;
    private final Clock clock;

    SubscriptionViews(
            Subscriptions subscriptions,
            Plans plans,
            Charges charges,
            CatalogUsage catalog,
            PlanLimits limits,
            Clock clock) {
        this.clock = clock;
        this.limits = limits;
        this.subscriptions = subscriptions;
        this.plans = plans;
        this.charges = charges;
        this.catalog = catalog;
    }

    @Transactional(readOnly = true)
    SubscriptionResponse of(UUID shopId) {
        Subscription s =
                subscriptions.find(shopId).orElseThrow(() -> new SubscriptionRejectedException(Reason.NOT_FOUND));
        Plans.Plan plan =
                plans.find(s.planCode).orElseThrow(() -> new IllegalStateException("Offre inconnue : " + s.planCode));
        Optional<Subscriptions.Quote> quote = subscriptions.quote(s);
        var usage = catalog.products(shopId);
        return new SubscriptionResponse(
                s.status,
                plan.code(),
                plan.name(),
                s.trialEndsAt,
                s.currentPeriodStart,
                s.currentPeriodEnd,
                s.graceEndsAt,
                s.pausedAt,
                quote.isPresent(),
                s.status.allowsPublication(),
                quote.map(q -> new SubscriptionResponse.Pricing(
                                q.currency(),
                                q.amount(),
                                q.charge().feeAmount(),
                                q.charge().payableAmount()))
                        .orElse(null),
                charges.open(shopId)
                        .map(c -> new SubscriptionResponse.OpenCharge(
                                c.id(), c.periodStart(), c.periodEnd(), c.grossAmount(), c.feeAmount(), c.currency()))
                        .orElse(null),
                new SubscriptionResponse.Quotas(
                        new SubscriptionResponse.Usage(usage.used(), usage.max()), plan.maxStaff()),
                // Même réponse que l'accès des employés (essai : aucune offre payée).
                limits.includes(shopId, PlanLimits.TEAM),
                plans.nextPrice(plan.code(), s.country.currency().getCurrencyCode(), clock.instant())
                        .map(p -> new SubscriptionResponse.UpcomingPrice(p.currency(), p.amount(), p.validFrom()))
                        .orElse(null));
    }
}
