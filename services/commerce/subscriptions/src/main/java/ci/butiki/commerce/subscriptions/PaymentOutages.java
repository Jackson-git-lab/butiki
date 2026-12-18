package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.tenancy.Country;
import java.time.Duration;
import java.time.Instant;

/** Temps pendant lequel le paiement d'abonnement d'un pays n'était pas disponible. */
interface PaymentOutages {

    Duration downtime(Country country, Instant from, Instant to);
}
