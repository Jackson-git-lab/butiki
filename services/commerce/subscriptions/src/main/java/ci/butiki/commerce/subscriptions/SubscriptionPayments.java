package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.subscriptions.Charges.Charge;
import ci.butiki.commerce.subscriptions.Plans.Plan;
import ci.butiki.commerce.subscriptions.SubscriptionRejectedException.Reason;
import ci.butiki.commerce.tenancy.ShopContext;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Paiement d'un abonnement : ouverture de l'échéance au clic « Payer » (ou par le lien de renouvellement), demande à
 * Paiements par l'outbox, puis application du paiement confirmé. Les règles de période restent dans {@link Lifecycle}.
 */
@Service
class SubscriptionPayments {

    static final String AWAITING_PAYMENT = "commerce.subscription.awaiting-payment";
    private static final Logger LOG = LoggerFactory.getLogger(SubscriptionPayments.class);
    private static final String SYSTEM = "SYSTEM";
    private static final String OPEN = "OPEN";
    private static final String CANCELLED = "CANCELLED";

    /**
     * Paiement confirmé par Paiements.
     *
     * @param amount prix de l'offre, en unités mineures de {@code currency}
     * @param paidAt heure du paiement, prise de l'enveloppe de l'événement
     */
    record Settlement(UUID shopId, UUID chargeId, UUID paymentId, long amount, String currency, Instant paidAt) {}

    private final Subscriptions subscriptions;
    private final SubscriptionStore store;
    private final Plans plans;
    private final Charges charges;
    private final SubscriptionOutbox outbox;
    private final Invoices invoices;
    private final PaymentTokens tokens;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;
    private final Lifecycle lifecycle;

    SubscriptionPayments(
            Subscriptions subscriptions,
            SubscriptionStore store,
            Plans plans,
            Charges charges,
            SubscriptionOutbox outbox,
            Invoices invoices,
            SubscriptionProperties properties,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.subscriptions = subscriptions;
        this.store = store;
        this.plans = plans;
        this.charges = charges;
        this.outbox = outbox;
        this.invoices = invoices;
        this.tokens = new PaymentTokens(properties.paymentLinkKey());
        this.transactionManager = transactionManager;
        this.clock = clock;
        this.lifecycle = new Lifecycle(properties.graceDays(), properties.renewalLeadDays());
    }

    /** Clic « Payer » du propriétaire. */
    CheckoutResponse checkout(UUID shopId, String planCode, Long expectedGrossAmount) {
        if (planCode == null || expectedGrossAmount == null) {
            throw new SubscriptionRejectedException(Reason.CHECKOUT_INVALID);
        }
        return inShop(shopId, s -> {
            if (!planCode.equals(s.planCode)) {
                throw new SubscriptionRejectedException(Reason.CHECKOUT_INVALID);
            }
            if (!subscriptions.payable(s)) {
                throw new SubscriptionRejectedException(Reason.NOT_DUE);
            }
            return request(s, expectedGrossAmount);
        });
    }

    /**
     * Paiement par le lien de renouvellement : seulement la période désignée, et seulement tant qu'elle est due.
     * Vide si le lien ne correspond (plus) à aucune période due.
     */
    Optional<CheckoutResponse> renewalCheckout(RenewalLinks.Link link, Long expectedGrossAmount) {
        return inShop(
                link.shopId(), s -> isDue(s, link) ? Optional.of(request(s, expectedGrossAmount)) : Optional.empty());
    }

    /** Période due désignée par le lien, avec ses montants ; vide si elle n'est plus due. */
    Optional<RenewalPage> renewalPage(RenewalLinks.Link link) {
        return inShop(link.shopId(), s -> {
            if (!isDue(s, link)) {
                return Optional.<RenewalPage>empty();
            }
            // Ce qui sera encaissé : l'échéance ouverte (prix du jour où elle a été ouverte), sinon le tarif du jour.
            Optional<Charges.Open> open = charges.open(s.shopId);
            if (open.isPresent()) {
                Charges.Open o = open.get();
                Plan plan = plans.find(o.planCode()).orElseThrow();
                return Optional.of(new RenewalPage(
                        plan.name(),
                        o.periodStart(),
                        o.periodEnd(),
                        true,
                        o.grossAmount(),
                        o.feeAmount(),
                        o.currency()));
            }
            Optional<Subscriptions.Quote> quote = subscriptions.quote(s);
            Plan plan = plans.find(s.planCode).orElseThrow();
            Instant start = Subscriptions.continuing(s) ? s.currentPeriodEnd : clock.instant();
            return Optional.of(new RenewalPage(
                    plan.name(),
                    start,
                    Lifecycle.addMonths(start, plan.periodMonths(), s.country),
                    quote.isPresent(),
                    quote.map(q -> q.charge().payableAmount()).orElse(null),
                    quote.map(q -> q.charge().feeAmount()).orElse(null),
                    quote.map(Subscriptions.Quote::currency).orElse(null)));
        });
    }

    /** Ce que montre la page du lien : la période et le prix, rien de la boutique. */
    record RenewalPage(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String planName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant periodStart,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant periodEnd,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean paymentAvailable,

            Long grossAmount,
            Long feeAmount,
            String currency) {}

    /** La dernière échéance de la boutique, ouverte ou non. */
    Optional<CheckoutResponse> latest(UUID shopId) {
        return inShop(shopId, s -> charges.latest(shopId).map(this::response));
    }

    private boolean isDue(Subscription s, RenewalLinks.Link link) {
        boolean dueStatus = s.status == SubscriptionStatus.ACTIVE
                || s.status == SubscriptionStatus.PAST_DUE
                || s.status == SubscriptionStatus.PAUSED;
        return dueStatus
                && s.currentPeriodEnd != null
                && s.currentPeriodEnd.getEpochSecond() == link.periodStart().getEpochSecond()
                && subscriptions.payable(s);
    }

    private CheckoutResponse request(Subscription s, Long expectedGrossAmount) {
        Charges.Open open = subscriptions.ensureOpenCharge(s);
        if (expectedGrossAmount != null && open.grossAmount() != expectedGrossAmount) {
            throw new SubscriptionRejectedException(Reason.AMOUNT_CHANGED);
        }
        Plan plan = plans.find(open.planCode()).orElseThrow();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("chargeId", open.id().toString());
        data.put("label", label(plan, open, s));
        data.put("planCode", plan.code());
        data.put("periodStart", open.periodStart().toString());
        data.put("periodEnd", open.periodEnd().toString());
        data.put("merchantAmount", open.merchantAmount());
        data.put("feeAmount", open.feeAmount());
        data.put("grossAmount", open.grossAmount());
        data.put("currency", open.currency());
        data.put("collectionRateBps", open.collectionRateBps());
        data.put("payoutRateBps", open.payoutRateBps());
        data.put("country", s.country.code());
        // Chaque clic republie : Paiements garde l'essai ouvert ou payé et n'en crée un nouveau qu'après un échec.
        outbox.publish(s.shopId, AWAITING_PAYMENT, data, clock.instant());
        return new CheckoutResponse(
                open.id(),
                OPEN,
                tokens.issue(open.id()),
                open.grossAmount(),
                open.feeAmount(),
                open.currency(),
                open.periodStart(),
                open.periodEnd(),
                null);
    }

    /** « Essentiel, 3 déc. – 2 janv. » : la dernière journée de la période, dans le fuseau du pays. */
    private static String label(Plan plan, Charges.Open open, Subscription s) {
        ZoneId zone = s.country.timeZone();
        var format = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH);
        return plan.name() + ", " + format.format(open.periodStart().atZone(zone)) + " – "
                + format.format(open.periodEnd().minus(Duration.ofDays(1)).atZone(zone));
    }

    private CheckoutResponse response(Charge c) {
        return new CheckoutResponse(
                c.id(),
                c.status(),
                tokens.issue(c.id()),
                c.grossAmount(),
                c.feeAmount(),
                c.currency(),
                c.periodStart(),
                c.periodEnd(),
                c.paidAt());
    }

    /**
     * Applique un paiement confirmé, dans la transaction et la boutique du consommateur (qui a déjà marqué
     * l'événement traité). Échéance ouverte : période payée, abonnement actif, pause levée. Échéance déjà payée par
     * un autre paiement : un mois en crédit, jamais de remboursement automatique.
     *
     * @throws NoSuchElementException boutique ou échéance inconnue
     * @throws IllegalArgumentException montant, devise ou boutique fermée : rien n'est applicable
     */
    void settle(Settlement payment) {
        Subscription before =
                store.lock(payment.shopId()).orElseThrow(() -> new NoSuchElementException("Abonnement inconnu"));
        Charge charge = charges.find(payment.shopId(), payment.chargeId())
                .orElseThrow(() -> new NoSuchElementException("Échéance inconnue : " + payment.chargeId()));
        if (!charge.currency().equals(payment.currency()) || charge.merchantAmount() != payment.amount()) {
            throw new IllegalArgumentException("Montant ou devise différents de l'échéance " + payment.chargeId());
        }
        if (payment.paymentId().equals(charge.paymentId())) {
            return;
        }
        if (before.status == SubscriptionStatus.CLOSED) {
            throw new IllegalArgumentException("Boutique fermée : paiement de " + payment.chargeId() + " à rembourser");
        }
        boolean covers = OPEN.equals(charge.status())
                || (CANCELLED.equals(charge.status()) && before.status != SubscriptionStatus.ACTIVE);
        if (covers) {
            pay(before, charge, payment);
        } else {
            credit(before, charge, payment);
        }
    }

    private void pay(Subscription before, Charge charge, Settlement payment) {
        // L'offre payée est celle de l'échéance, pas celle que portait l'abonnement quand elle a été ouverte.
        Plan plan = plans.find(charge.planCode()).orElseThrow();
        Transition paid = lifecycle.pay(before, payment.paidAt(), plan.periodMonths());
        Subscription after = paid.after();
        after.planCode = plan.code();
        boolean late = before.status == SubscriptionStatus.PAST_DUE || before.status == SubscriptionStatus.PAUSED;
        charges.markPaid(
                before.shopId,
                charge.id(),
                !charges.hasPaid(before.shopId),
                after.currentPeriodStart,
                after.currentPeriodEnd,
                payment.paymentId(),
                payment.paidAt(),
                late);
        store.update(after);
        invoices.issue(
                before.shopId,
                before.country,
                charge.id(),
                payment.paymentId(),
                false,
                plan.name(),
                after.currentPeriodStart,
                after.currentPeriodEnd,
                charge.merchantAmount(),
                charge.feeAmount(),
                charge.currency());
        Map<String, Object> detail = new LinkedHashMap<>(paid.detail());
        detail.put("method", "ONLINE");
        detail.put("chargeId", charge.id().toString());
        detail.put("paymentId", payment.paymentId().toString());
        store.appendEvent(before.shopId, "PAID", before.status, after.status, detail, SYSTEM);
        subscriptions.syncShop(before, after);
    }

    /** Double paiement : la période en trop sert à la prochaine échéance. */
    private void credit(Subscription before, Charge charge, Settlement payment) {
        Subscription credited = before.copy();
        credited.creditPeriods++;
        store.update(credited);
        invoices.issue(
                before.shopId,
                before.country,
                charge.id(),
                payment.paymentId(),
                true,
                plans.find(charge.planCode()).orElseThrow().name(),
                null,
                null,
                charge.merchantAmount(),
                charge.feeAmount(),
                charge.currency());
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("chargeId", payment.chargeId().toString());
        detail.put("paymentId", payment.paymentId().toString());
        detail.put("amount", payment.amount());
        detail.put("currency", payment.currency());
        store.appendEvent(before.shopId, "DOUBLE_PAYMENT", before.status, before.status, detail, SYSTEM);
        LOG.warn(
                "Double paiement de l'échéance {} (boutique {}, paiement {}) : un mois en crédit",
                payment.chargeId(),
                before.shopId,
                payment.paymentId());
    }

    /** Une transaction dans la boutique, abonnement verrouillé. */
    private <T> T inShop(UUID shopId, Function<Subscription, T> work) {
        return ShopContext.run(
                shopId,
                () -> new TransactionTemplate(transactionManager).execute(status -> {
                    Subscription s =
                            store.lock(shopId).orElseThrow(() -> new SubscriptionRejectedException(Reason.NOT_FOUND));
                    if (s.status == SubscriptionStatus.CLOSED) {
                        throw new SubscriptionRejectedException(Reason.CLOSED);
                    }
                    return work.apply(s);
                }));
    }
}
