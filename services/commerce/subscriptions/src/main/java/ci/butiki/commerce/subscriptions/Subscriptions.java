package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.payment.OnlineCharge;
import ci.butiki.commerce.subscriptions.Plans.Plan;
import ci.butiki.commerce.subscriptions.SubscriptionRejectedException.Reason;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopCreated;
import ci.butiki.commerce.tenancy.ShopPause;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Cycle de vie des abonnements : ouverture de l'essai, pas planifiés (fin d'essai, échéance, grâce, pause) et
 * période enregistrée hors ligne. Les règles sont dans {@link Lifecycle} ; ici, la base, la mise en pause de la
 * boutique et le journal.
 */
@Service
class Subscriptions {

    private static final Logger LOG = LoggerFactory.getLogger(Subscriptions.class);
    private static final String SYSTEM = "SYSTEM";
    /** Garde-fou : un pas échu en entraîne parfois un autre (échéance puis grâce), jamais des dizaines. */
    private static final int MAX_STEPS = 50;

    private static final int NOTE_MAX = 200;

    private final SubscriptionStore store;
    private final Plans plans;
    private final Charges charges;
    private final Invoices invoices;
    private final SubscriptionProperties properties;
    private final PaymentOutages outages;
    private final ShopPause shopPause;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final Lifecycle lifecycle;

    Subscriptions(
            SubscriptionStore store,
            Plans plans,
            Charges charges,
            Invoices invoices,
            SubscriptionProperties properties,
            PaymentOutages outages,
            ShopPause shopPause,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.store = store;
        this.plans = plans;
        this.charges = charges;
        this.invoices = invoices;
        this.properties = properties;
        this.outages = outages;
        this.shopPause = shopPause;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
        this.lifecycle = new Lifecycle(properties.graceDays(), properties.renewalLeadDays());
    }

    /**
     * Appelé dans la transaction de création de la boutique. Un seul essai par propriétaire : sa boutique suivante
     * commence avec l'essai déjà terminé.
     */
    @EventListener
    void on(ShopCreated created) {
        store.lockOwner(created.ownerAccountId());
        boolean trial = !store.ownerHasTrial(created.ownerAccountId());
        Subscription s = lifecycle.start(
                created.shopId(),
                created.ownerAccountId(),
                created.country(),
                Plans.DEFAULT,
                trial,
                clock.instant(),
                properties.trialDays());
        store.insert(s);
        store.appendEvent(
                s.shopId, trial ? "TRIAL_STARTED" : "CREATED_WITHOUT_TRIAL", null, s.status, Map.of(), SYSTEM);
    }

    Optional<Subscription> find(UUID shopId) {
        return store.find(shopId);
    }

    /**
     * Fait les pas échus, par lots. Chaque boutique a sa transaction, ouverte dans son contexte, et sa ligne est
     * prise avec {@code FOR UPDATE SKIP LOCKED} : deux instances ne la traitent pas ensemble.
     *
     * @return le nombre de boutiques dont l'abonnement a changé
     */
    int processDue(int batchSize) {
        int total = 0;
        int handled;
        do {
            handled = 0;
            List<UUID> due = store.dueShopIds(clock.instant(), batchSize);
            for (UUID shopId : due) {
                try {
                    Boolean done = ShopContext.run(shopId, () -> tx.execute(status -> advance(shopId)));
                    if (Boolean.TRUE.equals(done)) {
                        handled++;
                    }
                } catch (RuntimeException e) {
                    // Une boutique en échec ne bloque pas les autres ; elle sera reprise au prochain passage.
                    LOG.warn("Abonnement de {} non avancé : {}", shopId, e.toString());
                }
            }
            total += handled;
        } while (handled == batchSize);
        return total;
    }

    private boolean advance(UUID shopId) {
        Optional<Subscription> locked = store.lockIfFree(shopId);
        if (locked.isEmpty()) {
            return false;
        }
        Subscription initial = locked.get();
        Instant now = clock.instant();
        Optional<Plan> plan = plans.find(initial.planCode);
        int months = plan.map(Plan::periodMonths).orElse(1);
        Subscription current = initial;
        List<Transition> steps = new java.util.ArrayList<>();
        for (int i = 0; i < MAX_STEPS; i++) {
            var context = new Lifecycle.Context(
                    now, quote(current).isPresent(), months, (from, to) -> outages.downtime(initial.country, from, to));
            Optional<Transition> step = lifecycle.advance(current, context);
            if (step.isEmpty()) {
                break;
            }
            steps.add(step.get());
            current = step.get().after();
        }
        if (steps.isEmpty()) {
            return false;
        }
        store.update(current);
        SubscriptionStatus from = initial.status;
        for (Transition step : steps) {
            if (step.type() != null) {
                store.appendEvent(shopId, step.type(), from, step.after().status, step.detail(), SYSTEM);
            }
            from = step.after().status;
        }
        syncShop(initial, current);
        if (steps.stream().anyMatch(step -> Lifecycle.RENEWAL_OPENED.equals(step.type()))) {
            ensureOpenCharge(current);
        }
        return true;
    }

    /**
     * L'échéance à payer maintenant : celle qui est ouverte, sinon une nouvelle (une seule ouverte par boutique). Dans la
     * transaction de la boutique, abonnement verrouillé. Une échéance ouverte pour une période déjà passée (payée ou
     * enregistrée hors ligne entre-temps), ou dont le prix, les frais, la devise ou l'offre ont changé, est annulée
     * et remplacée.
     */
    Charges.Open ensureOpenCharge(Subscription s) {
        Quote quote = quote(s).orElseThrow(() -> new SubscriptionRejectedException(Reason.PAYMENT_UNAVAILABLE));
        Plan plan =
                plans.find(s.planCode).orElseThrow(() -> new IllegalStateException("Offre inconnue : " + s.planCode));
        boolean continuing = continuing(s);
        Instant start = continuing ? s.currentPeriodEnd : clock.instant();
        Optional<Charges.Open> open = charges.open(s.shopId);
        if (open.isPresent()) {
            Charges.Open current = open.get();
            // Après un essai ou une pause, la période commence au paiement : l'échéance ouverte reste valable. Elle
            // garde aussi son prix : un changement de tarif ne la touche pas, seuls les frais sont recalculés.
            if (current.planCode().equals(plan.code())
                    && current.currency().equals(quote.currency())
                    && (!continuing || current.periodStart().equals(start))) {
                Optional<Quote> kept = quoteFor(s.country, current.merchantAmount());
                if (kept.isPresent() && kept.get().charge().feeAmount() == current.feeAmount()) {
                    return current;
                }
                quote = kept.orElse(quote);
            }
            charges.cancel(s.shopId, current.id());
        }
        charges.insertOpen(
                s.shopId,
                plan.code(),
                start,
                Lifecycle.addMonths(start, plan.periodMonths(), s.country),
                !charges.hasPaid(s.shopId),
                quote.currency(),
                quote.amount(),
                quote.charge().feeAmount(),
                quote.charge().collectionRateBps(),
                quote.charge().payoutRateBps());
        return charges.open(s.shopId).orElseThrow();
    }

    /** La prochaine période suit la dernière période payée (sinon elle commence au paiement). */
    static boolean continuing(Subscription s) {
        return (s.status == SubscriptionStatus.ACTIVE || s.status == SubscriptionStatus.PAST_DUE)
                && s.currentPeriodEnd != null;
    }

    /**
     * Une échéance se paie quand il reste quelque chose à payer : une période payée d'avance ne se paie qu'à l'ouverture
     * du renouvellement, et pas du tout si un mois en crédit la couvre.
     */
    boolean payable(Subscription s) {
        return switch (s.status) {
            case TRIALING, TRIAL_ENDED, PAST_DUE, PAUSED -> true;
            case ACTIVE ->
                s.creditPeriods == 0
                        && !clock.instant()
                                .isBefore(s.currentPeriodEnd.minus(Duration.ofDays(properties.renewalLeadDays())));
            case CLOSED -> false;
        };
    }

    /**
     * Enregistre une période payée hors ligne (virement, espèces) : pays sans paiement en ligne, ou incident. Même effet
     * qu'un paiement : l'abonnement devient actif et la pause est levée.
     */
    Subscription activateManually(UUID shopId, long amount, String note, String actor) {
        String cleaned = note == null ? "" : note.strip();
        if (amount < 0 || cleaned.length() > NOTE_MAX) {
            throw new SubscriptionRejectedException(Reason.INVALID_MANUAL_PERIOD);
        }
        return ShopContext.run(
                shopId,
                () -> tx.execute(status -> {
                    Subscription before =
                            store.lock(shopId).orElseThrow(() -> new SubscriptionRejectedException(Reason.NOT_FOUND));
                    if (before.status == SubscriptionStatus.CLOSED) {
                        throw new SubscriptionRejectedException(Reason.CLOSED);
                    }
                    Instant now = clock.instant();
                    Plan plan = plans.find(before.planCode)
                            .orElseThrow(() -> new IllegalStateException("Offre inconnue : " + before.planCode));
                    Transition paid = lifecycle.pay(before, now, plan.periodMonths());
                    Subscription after = paid.after();
                    UUID chargeId = charges.insertManualPaid(
                            shopId,
                            plan.code(),
                            after.currentPeriodStart,
                            after.currentPeriodEnd,
                            !charges.hasPaid(shopId),
                            amount,
                            before.country.currency().getCurrencyCode(),
                            now,
                            cleaned.isEmpty() ? null : cleaned);
                    store.update(after);
                    invoices.issue(
                            shopId,
                            before.country,
                            chargeId,
                            null,
                            false,
                            plan.name(),
                            after.currentPeriodStart,
                            after.currentPeriodEnd,
                            amount,
                            0,
                            before.country.currency().getCurrencyCode());
                    Map<String, Object> detail = new LinkedHashMap<>(paid.detail());
                    detail.put("method", "MANUAL");
                    detail.put("chargeId", chargeId.toString());
                    store.appendEvent(shopId, "PAID", before.status, after.status, detail, actor);
                    syncShop(before, after);
                    return after;
                }));
    }

    /** Boutique fermée : plus de tâche, et l'échéance ouverte est annulée. Dans la transaction de la fermeture. */
    void close(UUID shopId, String actor) {
        store.lock(shopId)
                .filter(before -> before.status != SubscriptionStatus.CLOSED)
                .ifPresent(before -> {
                    Transition closed = lifecycle.close(before);
                    store.update(closed.after());
                    store.appendEvent(
                            shopId, closed.type(), before.status, closed.after().status, closed.detail(), actor);
                    charges.open(shopId).ifPresent(open -> charges.cancel(shopId, open.id()));
                });
    }

    /** Boutique rouverte par l'équipe, dans la transaction de la réouverture. */
    void reopen(UUID shopId, String actor) {
        store.lock(shopId)
                .filter(before -> before.status == SubscriptionStatus.CLOSED)
                .ifPresent(before -> {
                    Instant now = clock.instant();
                    Transition reopened = lifecycle.reopen(before, now);
                    Subscription after = reopened.after();
                    store.update(after);
                    store.appendEvent(shopId, reopened.type(), before.status, after.status, reopened.detail(), actor);
                    if (after.status == SubscriptionStatus.PAUSED) {
                        shopPause.pause(shopId, now);
                    } else {
                        shopPause.resume(shopId);
                    }
                });
    }

    /** Pause et reprise de la boutique, dans la transaction de l'abonnement. */
    void syncShop(Subscription before, Subscription after) {
        if (after.status == SubscriptionStatus.PAUSED && before.status != SubscriptionStatus.PAUSED) {
            shopPause.pause(after.shopId, after.pausedAt);
        } else if (before.status == SubscriptionStatus.PAUSED && after.status != SubscriptionStatus.PAUSED) {
            shopPause.resume(after.shopId);
        }
    }

    /**
     * Prix de l'offre dans la devise de la boutique et frais de paiement ; vide si la boutique ne peut pas payer en
     * ligne (pas de prix dans sa devise, pas de compte de paiement dans son pays, ou montant hors limites).
     */
    Optional<Quote> quote(Subscription s) {
        return quote(s.planCode, s.country);
    }

    Optional<Quote> quote(String planCode, Country country) {
        return plans.price(planCode, country.currency().getCurrencyCode(), clock.instant())
                .flatMap(price -> quoteFor(country, price));
    }

    /** Frais de paiement d'un montant donné dans la devise du pays. */
    private Optional<Quote> quoteFor(Country country, long amount) {
        return properties
                .termsFor(country)
                .flatMap(terms -> terms.charge(amount))
                .map(charge -> new Quote(country.currency().getCurrencyCode(), amount, charge));
    }

    /**
     * @param amount prix de l'offre, ce que reçoit Butiki
     * @param charge frais et total à payer
     */
    record Quote(String currency, long amount, OnlineCharge charge) {}
}
