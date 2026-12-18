package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.tenancy.Country;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Abonnement d'une boutique, tel que lu en base. Les champs de période décrivent la <b>dernière période payée</b> :
 * payer d'avance la prolonge. {@link Lifecycle} le copie avant de le modifier, jamais en place.
 */
final class Subscription {

    final UUID shopId;
    final UUID ownerAccountId;
    final Country country;
    final long version;

    String planCode;
    SubscriptionStatus status;
    /** Cette boutique a reçu l'essai du propriétaire (un seul par propriétaire). */
    boolean trialGranted;

    Instant trialEndsAt;
    Instant currentPeriodStart;
    Instant currentPeriodEnd;
    Instant graceEndsAt;
    /** Jours de grâce ajoutés parce que le paiement en ligne était indisponible. */
    Duration graceExtension = Duration.ZERO;

    Instant pausedAt;
    int creditPeriods;
    Instant nextActionAt;

    Subscription(UUID shopId, UUID ownerAccountId, Country country, long version) {
        this.shopId = shopId;
        this.ownerAccountId = ownerAccountId;
        this.country = country;
        this.version = version;
    }

    Subscription copy() {
        Subscription c = new Subscription(shopId, ownerAccountId, country, version);
        c.planCode = planCode;
        c.status = status;
        c.trialGranted = trialGranted;
        c.trialEndsAt = trialEndsAt;
        c.currentPeriodStart = currentPeriodStart;
        c.currentPeriodEnd = currentPeriodEnd;
        c.graceEndsAt = graceEndsAt;
        c.graceExtension = graceExtension;
        c.pausedAt = pausedAt;
        c.creditPeriods = creditPeriods;
        c.nextActionAt = nextActionAt;
        return c;
    }
}
