package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.tenancy.Country;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Machine à états de l'abonnement, sans accès à la base ni à l'horloge : chaque pas se calcule à partir des dates
 * enregistrées et de l'heure donnée, donc une tâche qui repasse en retard arrive au même résultat.
 *
 * <pre>
 * TRIALING --(fin d'essai)--> TRIAL_ENDED --(paiement)--> ACTIVE
 * ACTIVE --(échéance passée)--> PAST_DUE --(grâce finie)--> PAUSED --(paiement)--> ACTIVE
 * </pre>
 *
 * Avant l'échéance, un pas intermédiaire (J-5 par défaut) ouvre l'échéance de la période suivante : la date du prochain
 * pas est alors antérieure à la fin de la période payée.
 *
 * Une panne du paiement en ligne ne met jamais une boutique en pause : si elle a duré plus d'une heure pendant la
 * grâce, la grâce est prolongée d'autant.
 */
final class Lifecycle {

    /** Indisponibilité du paiement tolérée avant de prolonger la grâce. */
    static final Duration OUTAGE_TOLERANCE = Duration.ofHours(1);
    /** Essai terminé mais aucun moyen de payer : on revérifie une fois par jour. */
    static final Duration TRIAL_RECHECK = Duration.ofDays(1);
    /** Nom du pas qui ouvre l'échéance du renouvellement. */
    static final String RENEWAL_OPENED = "RENEWAL_OPENED";

    private final int graceDays;
    private final int renewalLeadDays;

    /**
     * @param renewalLeadDays jours avant la fin de la période où l'échéance suivante est ouverte ; 0 : pas de pas
     *     intermédiaire
     */
    Lifecycle(int graceDays, int renewalLeadDays) {
        this.graceDays = graceDays;
        this.renewalLeadDays = renewalLeadDays;
    }

    /** Durée pendant laquelle le paiement d'abonnement a été indisponible dans l'intervalle. */
    @FunctionalInterface
    interface Downtimes {
        Duration between(Instant from, Instant to);
    }

    /**
     * @param paymentAvailable la boutique peut payer en ligne (prix dans sa devise et compte de paiement de son pays)
     * @param periodMonths durée d'une période de l'offre
     */
    record Context(Instant now, boolean paymentAvailable, int periodMonths, Downtimes downtimes) {}

    /** Première ligne : essai de {@code trialDays} jours, ou sans essai si le propriétaire l'a déjà eu. */
    Subscription start(
            UUID shopId,
            UUID ownerAccountId,
            Country country,
            String planCode,
            boolean trial,
            Instant now,
            int trialDays) {
        Subscription s = new Subscription(shopId, ownerAccountId, country, 0);
        s.planCode = planCode;
        s.trialGranted = trial;
        s.status = trial ? SubscriptionStatus.TRIALING : SubscriptionStatus.TRIAL_ENDED;
        s.trialEndsAt = trial ? now.plus(Duration.ofDays(trialDays)) : now;
        s.nextActionAt = schedule(s);
        return s;
    }

    /** Le prochain pas à faire à {@code context.now()}, s'il y en a un. */
    Optional<Transition> advance(Subscription current, Context context) {
        Instant now = context.now();
        if (current.nextActionAt == null || current.nextActionAt.isAfter(now)) {
            return Optional.empty();
        }
        Subscription s = current.copy();
        return Optional.of(
                switch (current.status) {
                    case TRIALING -> endTrial(s, context);
                    case ACTIVE -> endPeriod(s, context);
                    case PAST_DUE -> endGrace(s, context);
                    default -> {
                        // Rien à planifier : on efface la date pour ne plus repasser.
                        s.nextActionAt = null;
                        yield Transition.of(s, null, Map.of());
                    }
                });
    }

    private Transition endTrial(Subscription s, Context context) {
        if (!context.paymentAvailable()) {
            // Pas de moyen de payer : l'essai se prolonge, ce n'est pas la faute du commerçant.
            s.nextActionAt = context.now().plus(TRIAL_RECHECK);
            return Transition.of(s, null, Map.of());
        }
        s.status = SubscriptionStatus.TRIAL_ENDED;
        s.nextActionAt = schedule(s);
        return Transition.of(s, "TRIAL_ENDED", Map.of());
    }

    private Transition endPeriod(Subscription s, Context context) {
        if (renewalPending(s)) {
            // L'échéance suivante s'ouvre ; la fin de période reste à traiter à sa date.
            s.nextActionAt = s.currentPeriodEnd;
            boolean opens = s.creditPeriods == 0 && context.paymentAvailable();
            return Transition.of(s, opens ? RENEWAL_OPENED : null, opens ? periodDetail(s) : Map.of());
        }
        if (s.creditPeriods > 0) {
            // Une période déjà payée en double : elle couvre cette échéance.
            s.creditPeriods--;
            s.currentPeriodStart = s.currentPeriodEnd;
            s.currentPeriodEnd = addMonths(s.currentPeriodStart, context.periodMonths(), s.country);
            s.nextActionAt = schedule(s);
            return Transition.of(s, "CREDIT_USED", periodDetail(s));
        }
        s.status = SubscriptionStatus.PAST_DUE;
        s.graceExtension = Duration.ZERO;
        s.graceEndsAt = graceEnd(s);
        s.nextActionAt = schedule(s);
        return Transition.of(s, "PAST_DUE", Map.of("graceEndsAt", s.graceEndsAt.toString()));
    }

    private Transition endGrace(Subscription s, Context context) {
        Duration down = context.downtimes().between(s.currentPeriodEnd, s.graceEndsAt);
        if (down.compareTo(OUTAGE_TOLERANCE) > 0 && down.compareTo(s.graceExtension) > 0) {
            s.graceExtension = down;
            s.graceEndsAt = graceEnd(s);
            s.nextActionAt = schedule(s);
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("extendedSeconds", down.toSeconds());
            detail.put("graceEndsAt", s.graceEndsAt.toString());
            return Transition.of(s, "GRACE_EXTENDED", detail);
        }
        s.status = SubscriptionStatus.PAUSED;
        s.pausedAt = context.now();
        s.nextActionAt = schedule(s);
        return Transition.of(s, "PAUSED", Map.of());
    }

    /**
     * Un paiement constaté. Pendant la période ou la grâce, la nouvelle période commence à la fin de la précédente
     * (ni jour perdu en payant d'avance, ni jour offert en payant en retard) ; après un essai ou une pause, elle
     * commence à la date du paiement.
     */
    Transition pay(Subscription current, Instant paidAt, int periodMonths) {
        Subscription s = current.copy();
        if (s.status == SubscriptionStatus.TRIALING && paidAt.isBefore(s.trialEndsAt)) {
            // Payer met fin à l'essai.
            s.trialEndsAt = paidAt;
        }
        boolean continuing = (s.status == SubscriptionStatus.ACTIVE || s.status == SubscriptionStatus.PAST_DUE)
                && s.currentPeriodEnd != null;
        s.currentPeriodStart = continuing ? s.currentPeriodEnd : paidAt;
        s.currentPeriodEnd = addMonths(s.currentPeriodStart, periodMonths, s.country);
        s.status = SubscriptionStatus.ACTIVE;
        s.graceEndsAt = null;
        s.graceExtension = Duration.ZERO;
        s.pausedAt = null;
        s.nextActionAt = schedule(s);
        return Transition.of(s, "PAID", periodDetail(s));
    }

    /** Le pas prévu est l'ouverture de l'échéance, pas la fin de la période. */
    private static boolean renewalPending(Subscription s) {
        return s.nextActionAt.isBefore(s.currentPeriodEnd);
    }

    /** Boutique fermée : plus aucune tâche. */
    Transition close(Subscription current) {
        Subscription s = current.copy();
        s.status = SubscriptionStatus.CLOSED;
        s.nextActionAt = null;
        return Transition.of(s, "CLOSED", Map.of());
    }

    /**
     * Boutique rouverte : l'abonnement reprend selon ce qui a été payé. Période ou essai encore en cours : il continue ;
     * jamais payé : essai terminé ; période dépassée : en pause, sans nouvelle grâce.
     */
    Transition reopen(Subscription current, Instant now) {
        Subscription s = current.copy();
        s.graceEndsAt = null;
        s.graceExtension = Duration.ZERO;
        s.pausedAt = null;
        if (s.currentPeriodEnd != null) {
            if (s.currentPeriodEnd.isAfter(now)) {
                s.status = SubscriptionStatus.ACTIVE;
            } else {
                s.status = SubscriptionStatus.PAUSED;
                s.pausedAt = now;
            }
        } else {
            boolean onTrial = s.trialGranted && s.trialEndsAt != null && s.trialEndsAt.isAfter(now);
            s.status = onTrial ? SubscriptionStatus.TRIALING : SubscriptionStatus.TRIAL_ENDED;
        }
        s.nextActionAt = schedule(s);
        return Transition.of(s, "REOPENED", Map.of());
    }

    /** Fin d'une période de {@code months} mois civils dans le fuseau du pays ; le 31 devient le dernier jour du mois. */
    static Instant addMonths(Instant start, int months, Country country) {
        return start.atZone(country.timeZone()).plusMonths(months).toInstant();
    }

    private Instant graceEnd(Subscription s) {
        return s.currentPeriodEnd.plus(Duration.ofDays(graceDays)).plus(s.graceExtension);
    }

    /** Date du prochain pas ; {@code null} quand rien n'est à faire. */
    Instant schedule(Subscription s) {
        return switch (s.status) {
            case TRIALING -> s.trialEndsAt;
            case TRIAL_ENDED -> null;
            case ACTIVE -> s.currentPeriodEnd.minus(Duration.ofDays(renewalLeadDays));
            case PAST_DUE -> s.graceEndsAt;
            case PAUSED, CLOSED -> null;
        };
    }

    private static Map<String, Object> periodDetail(Subscription s) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("periodStart", s.currentPeriodStart.toString());
        detail.put("periodEnd", s.currentPeriodEnd.toString());
        return detail;
    }
}
