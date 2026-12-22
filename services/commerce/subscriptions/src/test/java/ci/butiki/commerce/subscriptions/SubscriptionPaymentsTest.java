package ci.butiki.commerce.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.subscriptions.Charges.Charge;
import ci.butiki.commerce.subscriptions.Charges.Open;
import ci.butiki.commerce.subscriptions.Plans.Plan;
import ci.butiki.commerce.subscriptions.SubscriptionPayments.Settlement;
import ci.butiki.commerce.subscriptions.SubscriptionRejectedException.Reason;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopPause;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

class SubscriptionPaymentsTest {

    private static final Instant NOW = Instant.parse("2026-12-17T08:00:00Z");
    private static final Plan ESSENTIEL = new Plan("ESSENTIEL", "Essentiel", 200, null, 1);

    private final SubscriptionStore store = mock(SubscriptionStore.class);
    private final Plans plans = mock(Plans.class);
    private final Charges charges = mock(Charges.class);
    private final Invoices invoices = mock(Invoices.class);
    private final ShopPause shopPause = mock(ShopPause.class);
    private final SubscriptionOutbox outbox = mock(SubscriptionOutbox.class);
    private final SubscriptionProperties properties = new SubscriptionProperties(
            14, 7, 5, "k", "k", Map.of(Country.CI, new SubscriptionProperties.Terms("XOF", 150, 150, 100, 2_000_000)));
    private final Lifecycle lifecycle = new Lifecycle(7, 5);
    private final UUID shop = UUID.randomUUID();
    private final UUID owner = UUID.randomUUID();
    private SubscriptionPayments payments;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        var transactions = mock(PlatformTransactionManager.class);
        var subscriptions = new Subscriptions(
                store,
                plans,
                charges,
                invoices,
                properties,
                mock(PaymentOutages.class),
                shopPause,
                clock,
                transactions);
        payments = new SubscriptionPayments(
                subscriptions, store, plans, charges, outbox, invoices, properties, clock, transactions);
        when(plans.find("ESSENTIEL")).thenReturn(Optional.of(ESSENTIEL));
        when(plans.price(eq("ESSENTIEL"), eq("XOF"), any())).thenReturn(Optional.of(5000L));
    }

    private Subscription trialEnded() {
        Subscription s =
                lifecycle.start(shop, owner, Country.CI, "ESSENTIEL", true, NOW.minus(Duration.ofDays(20)), 14);
        s.status = SubscriptionStatus.TRIAL_ENDED;
        s.nextActionAt = null;
        return s;
    }

    private Subscription active(Instant end) {
        Subscription s =
                lifecycle.pay(trialEnded(), end.minus(Duration.ofDays(30)), 1).after();
        s.currentPeriodEnd = end;
        return s;
    }

    private Open open(UUID id, Instant start) {
        return new Open(
                id, start, Lifecycle.addMonths(start, 1, Country.CI), 5000, 153, 5153, "XOF", "ESSENTIEL", 150, 150);
    }

    private static Charge charge(UUID id, String status, UUID paymentId) {
        return new Charge(
                id, status, NOW, NOW.plus(Duration.ofDays(30)), 5000, 153, 5153, "XOF", "ESSENTIEL", paymentId, null);
    }

    @Test
    void theClickOpensTheChargeAndPublishesTheRequestOnce() {
        Subscription s = trialEnded();
        UUID chargeId = UUID.randomUUID();
        when(store.lock(shop)).thenReturn(Optional.of(s));
        when(charges.open(shop)).thenReturn(Optional.empty(), Optional.of(open(chargeId, NOW)));

        CheckoutResponse response = payments.checkout(shop, "ESSENTIEL", 5153L);

        assertThat(response.chargeId()).isEqualTo(chargeId);
        assertThat(response.status()).isEqualTo("OPEN");
        assertThat(response.grossAmount()).isEqualTo(5153);
        assertThat(response.paymentToken()).hasSize(45);
        verify(charges)
                .insertOpen(
                        eq(shop),
                        eq("ESSENTIEL"),
                        eq(NOW),
                        any(),
                        eq(true),
                        eq("XOF"),
                        eq(5000L),
                        eq(153L),
                        eq(150),
                        eq(150));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> data = ArgumentCaptor.forClass(Map.class);
        verify(outbox).publish(eq(shop), eq("commerce.subscription.awaiting-payment"), data.capture(), eq(NOW));
        assertThat(data.getValue())
                .containsEntry("chargeId", chargeId.toString())
                .containsEntry("grossAmount", 5153L)
                .containsEntry("country", "CI")
                .containsEntry("planCode", "ESSENTIEL")
                .containsEntry("label", "Essentiel, 17 déc. – 16 janv.");
    }

    @Test
    void anotherClickReusesTheOpenChargeInsteadOfCreatingOne() {
        UUID chargeId = UUID.randomUUID();
        when(store.lock(shop)).thenReturn(Optional.of(trialEnded()));
        when(charges.open(shop)).thenReturn(Optional.of(open(chargeId, NOW.minus(Duration.ofHours(2)))));

        CheckoutResponse response = payments.checkout(shop, "ESSENTIEL", 5153L);

        assertThat(response.chargeId()).isEqualTo(chargeId);
        verify(charges, never())
                .insertOpen(any(), any(), any(), any(), anyBoolean(), any(), anyLong(), anyLong(), anyInt(), anyInt());
        verify(outbox).publish(eq(shop), anyString(), anyMap(), any());
    }

    @Test
    void anOpenChargeOfAPeriodAlreadyPaidIsCancelledAndReplaced() {
        Instant end = NOW.plus(Duration.ofDays(3));
        Subscription s = active(end);
        UUID stale = UUID.randomUUID();
        UUID fresh = UUID.randomUUID();
        when(store.lock(shop)).thenReturn(Optional.of(s));
        when(charges.open(shop))
                .thenReturn(Optional.of(open(stale, end.minus(Duration.ofDays(30)))), Optional.of(open(fresh, end)));
        when(charges.hasPaid(shop)).thenReturn(true);

        CheckoutResponse response = payments.checkout(shop, "ESSENTIEL", 5153L);

        assertThat(response.chargeId()).isEqualTo(fresh);
        verify(charges).cancel(shop, stale);
        verify(charges)
                .insertOpen(
                        eq(shop),
                        eq("ESSENTIEL"),
                        eq(end),
                        any(),
                        eq(false),
                        anyString(),
                        anyLong(),
                        anyLong(),
                        anyInt(),
                        anyInt());
    }

    @Test
    void theClickIsRefusedForABadAmountPlanOrWhenNothingIsDue() {
        when(store.lock(shop)).thenReturn(Optional.of(trialEnded()));
        when(charges.open(shop)).thenReturn(Optional.of(open(UUID.randomUUID(), NOW)));

        assertReason(() -> payments.checkout(shop, "ESSENTIEL", 5000L), Reason.AMOUNT_CHANGED);
        assertReason(() -> payments.checkout(shop, "PRO", 5153L), Reason.CHECKOUT_INVALID);
        assertReason(() -> payments.checkout(shop, null, 5153L), Reason.CHECKOUT_INVALID);
        assertReason(() -> payments.checkout(shop, "ESSENTIEL", null), Reason.CHECKOUT_INVALID);

        when(store.lock(shop)).thenReturn(Optional.of(active(NOW.plus(Duration.ofDays(20)))));
        assertReason(() -> payments.checkout(shop, "ESSENTIEL", 5153L), Reason.NOT_DUE);

        Subscription credited = active(NOW.plus(Duration.ofDays(2)));
        credited.creditPeriods = 1;
        when(store.lock(shop)).thenReturn(Optional.of(credited));
        assertReason(() -> payments.checkout(shop, "ESSENTIEL", 5153L), Reason.NOT_DUE);

        when(store.lock(shop))
                .thenReturn(Optional.of(lifecycle.close(trialEnded()).after()));
        assertReason(() -> payments.checkout(shop, "ESSENTIEL", 5153L), Reason.CLOSED);

        when(store.lock(shop)).thenReturn(Optional.empty());
        assertReason(() -> payments.checkout(shop, "ESSENTIEL", 5153L), Reason.NOT_FOUND);
        verify(outbox, never()).publish(any(), anyString(), anyMap(), any());
    }

    @Test
    void aShopWithoutPaymentTermsCannotPay() {
        Subscription s = lifecycle.start(shop, owner, Country.SN, "ESSENTIEL", false, NOW, 14);
        when(store.lock(shop)).thenReturn(Optional.of(s));
        when(plans.price(eq("ESSENTIEL"), eq("XOF"), any())).thenReturn(Optional.of(5000L));

        assertReason(() -> payments.checkout(shop, "ESSENTIEL", 5153L), Reason.PAYMENT_UNAVAILABLE);
    }

    @Test
    void theRenewalLinkPaysOnlyTheDuePeriod() {
        Instant end = NOW.plus(Duration.ofDays(3));
        Subscription s = active(end);
        UUID chargeId = UUID.randomUUID();
        when(store.lock(shop)).thenReturn(Optional.of(s));
        when(charges.open(shop)).thenReturn(Optional.of(open(chargeId, end)));

        var due = payments.renewalCheckout(new RenewalLinks.Link(shop, end), null);
        var paidAlready = payments.renewalCheckout(new RenewalLinks.Link(shop, end.minus(Duration.ofDays(30))), null);

        assertThat(due).hasValueSatisfying(r -> assertThat(r.chargeId()).isEqualTo(chargeId));
        assertThat(paidAlready).isEmpty();
        verify(outbox).publish(eq(shop), anyString(), anyMap(), any());
    }

    @Test
    void theRenewalPageShowsThePeriodAndThePriceOnly() {
        Instant end = NOW.plus(Duration.ofDays(3));
        when(store.lock(shop)).thenReturn(Optional.of(active(end)));

        var page = payments.renewalPage(new RenewalLinks.Link(shop, end)).orElseThrow();

        assertThat(page.planName()).isEqualTo("Essentiel");
        assertThat(page.periodStart()).isEqualTo(end);
        assertThat(page.grossAmount()).isEqualTo(5153);
        assertThat(page.paymentAvailable()).isTrue();
    }

    @Test
    void theRenewalPageShowsTheOpenChargeNotTodaysPrice() {
        Instant end = NOW.plus(Duration.ofDays(3));
        when(store.lock(shop)).thenReturn(Optional.of(active(end)));
        when(plans.price(eq("ESSENTIEL"), eq("XOF"), any())).thenReturn(Optional.of(6000L));
        when(charges.open(shop)).thenReturn(Optional.of(open(UUID.randomUUID(), end)));

        var page = payments.renewalPage(new RenewalLinks.Link(shop, end)).orElseThrow();

        assertThat(page.grossAmount()).isEqualTo(5153);
        assertThat(page.feeAmount()).isEqualTo(153);
        assertThat(page.currency()).isEqualTo("XOF");
    }

    @Test
    void aPriceChangedSinceTheOpenChargeCancelsItAndRefusesTheOldAmount() {
        Instant end = NOW.plus(Duration.ofDays(3));
        UUID oldId = UUID.randomUUID();
        when(store.lock(shop)).thenReturn(Optional.of(active(end)));
        when(plans.price(eq("ESSENTIEL"), eq("XOF"), any())).thenReturn(Optional.of(6000L));
        when(charges.open(shop))
                .thenReturn(
                        Optional.of(open(oldId, end)),
                        Optional.of(new Open(
                                UUID.randomUUID(),
                                end,
                                Lifecycle.addMonths(end, 1, Country.CI),
                                6000,
                                183,
                                6183,
                                "XOF",
                                "ESSENTIEL",
                                150,
                                150)));

        assertReason(() -> payments.renewalCheckout(new RenewalLinks.Link(shop, end), 5153L), Reason.AMOUNT_CHANGED);

        verify(charges).cancel(shop, oldId);
        verify(charges)
                .insertOpen(
                        eq(shop),
                        eq("ESSENTIEL"),
                        eq(end),
                        any(),
                        anyBoolean(),
                        eq("XOF"),
                        eq(6000L),
                        anyLong(),
                        anyInt(),
                        anyInt());
        verify(outbox, never()).publish(any(), anyString(), anyMap(), any());
    }

    @Test
    void aWrongExpectedAmountIsRefusedOnTheRenewalLink() {
        Instant end = NOW.plus(Duration.ofDays(3));
        when(store.lock(shop)).thenReturn(Optional.of(active(end)));
        when(charges.open(shop)).thenReturn(Optional.of(open(UUID.randomUUID(), end)));

        assertReason(() -> payments.renewalCheckout(new RenewalLinks.Link(shop, end), 1L), Reason.AMOUNT_CHANGED);
        verify(outbox, never()).publish(any(), anyString(), anyMap(), any());
    }

    private Settlement settlement(UUID chargeId, UUID paymentId) {
        return new Settlement(shop, chargeId, paymentId, 5000, "XOF", NOW);
    }

    @Test
    void aConfirmedPaymentMakesTheSubscriptionActiveAndLiftsThePause() {
        Subscription paused = trialEnded();
        paused.status = SubscriptionStatus.PAUSED;
        paused.currentPeriodEnd = NOW.minus(Duration.ofDays(10));
        UUID chargeId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();
        when(store.lock(shop)).thenReturn(Optional.of(paused));
        when(charges.find(shop, chargeId)).thenReturn(Optional.of(charge(chargeId, "OPEN", null)));
        when(charges.hasPaid(shop)).thenReturn(true);

        payments.settle(settlement(chargeId, paymentId));

        ArgumentCaptor<Subscription> after = ArgumentCaptor.forClass(Subscription.class);
        verify(store).update(after.capture());
        assertThat(after.getValue().status).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(after.getValue().currentPeriodStart).isEqualTo(NOW);
        assertThat(after.getValue().pausedAt).isNull();
        verify(charges).markPaid(eq(shop), eq(chargeId), eq(false), eq(NOW), any(), eq(paymentId), eq(NOW), eq(true));
        verify(shopPause).resume(shop);
        verify(invoices)
                .issue(
                        eq(shop),
                        eq(Country.CI),
                        eq(chargeId),
                        eq(paymentId),
                        eq(false),
                        eq("Essentiel"),
                        eq(NOW),
                        any(),
                        eq(5000L),
                        eq(153L),
                        eq("XOF"));
        verify(store)
                .appendEvent(
                        eq(shop),
                        eq("PAID"),
                        eq(SubscriptionStatus.PAUSED),
                        eq(SubscriptionStatus.ACTIVE),
                        anyMap(),
                        eq("SYSTEM"));
    }

    @Test
    void payingDuringTheTrialEndsItAndOpensTheShopPeriod() {
        Subscription trial =
                lifecycle.start(shop, owner, Country.CI, "ESSENTIEL", true, NOW.minus(Duration.ofDays(3)), 14);
        UUID chargeId = UUID.randomUUID();
        when(store.lock(shop)).thenReturn(Optional.of(trial));
        when(charges.find(shop, chargeId)).thenReturn(Optional.of(charge(chargeId, "OPEN", null)));

        payments.settle(settlement(chargeId, UUID.randomUUID()));

        ArgumentCaptor<Subscription> after = ArgumentCaptor.forClass(Subscription.class);
        verify(store).update(after.capture());
        assertThat(after.getValue().status).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(after.getValue().trialEndsAt).isEqualTo(NOW);
        verify(charges).markPaid(eq(shop), eq(chargeId), eq(true), any(), any(), any(), any(), eq(false));
    }

    @Test
    void thePaidPlanIsTheOneOfTheChargeNotTheOneOfTheSubscription() {
        Plan annual = new Plan("ANNUEL", "Annuel", 5000, 3, 12);
        when(plans.find("ANNUEL")).thenReturn(Optional.of(annual));
        Subscription s = trialEnded();
        UUID chargeId = UUID.randomUUID();
        when(store.lock(shop)).thenReturn(Optional.of(s));
        when(charges.find(shop, chargeId))
                .thenReturn(Optional.of(new Charge(
                        chargeId,
                        "OPEN",
                        NOW,
                        NOW.plus(Duration.ofDays(365)),
                        5000,
                        153,
                        5153,
                        "XOF",
                        "ANNUEL",
                        null,
                        null)));

        payments.settle(settlement(chargeId, UUID.randomUUID()));

        ArgumentCaptor<Subscription> after = ArgumentCaptor.forClass(Subscription.class);
        verify(store).update(after.capture());
        assertThat(after.getValue().planCode).isEqualTo("ANNUEL");
        assertThat(after.getValue().currentPeriodEnd).isEqualTo(Lifecycle.addMonths(NOW, 12, Country.CI));
        verify(invoices)
                .issue(
                        eq(shop),
                        eq(Country.CI),
                        eq(chargeId),
                        any(),
                        eq(false),
                        eq("Annuel"),
                        any(),
                        any(),
                        eq(5000L),
                        eq(153L),
                        eq("XOF"));
    }

    @Test
    void aSecondPaymentOfAPaidChargeIsAMonthInCredit() {
        Subscription s = active(NOW.plus(Duration.ofDays(20)));
        UUID chargeId = UUID.randomUUID();
        when(store.lock(shop)).thenReturn(Optional.of(s));
        when(charges.find(shop, chargeId)).thenReturn(Optional.of(charge(chargeId, "PAID", UUID.randomUUID())));

        payments.settle(settlement(chargeId, UUID.randomUUID()));

        ArgumentCaptor<Subscription> after = ArgumentCaptor.forClass(Subscription.class);
        verify(store).update(after.capture());
        assertThat(after.getValue().creditPeriods).isEqualTo(1);
        assertThat(after.getValue().status).isEqualTo(SubscriptionStatus.ACTIVE);
        verify(charges, never()).markPaid(any(), any(), anyBoolean(), any(), any(), any(), any(), anyBoolean());
        verify(invoices)
                .issue(
                        eq(shop),
                        eq(Country.CI),
                        eq(chargeId),
                        any(),
                        eq(true),
                        eq("Essentiel"),
                        eq(null),
                        eq(null),
                        eq(5000L),
                        eq(153L),
                        eq("XOF"));
        verify(store)
                .appendEvent(
                        eq(shop),
                        eq("DOUBLE_PAYMENT"),
                        eq(SubscriptionStatus.ACTIVE),
                        eq(SubscriptionStatus.ACTIVE),
                        anyMap(),
                        eq("SYSTEM"));
    }

    @Test
    void thePaymentAlreadyAppliedChangesNothing() {
        UUID chargeId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();
        when(store.lock(shop)).thenReturn(Optional.of(active(NOW.plus(Duration.ofDays(20)))));
        when(charges.find(shop, chargeId)).thenReturn(Optional.of(charge(chargeId, "PAID", paymentId)));

        payments.settle(settlement(chargeId, paymentId));

        verify(store, never()).update(any());
    }

    @Test
    void aPaymentThatMatchesNothingIsRefused() {
        UUID chargeId = UUID.randomUUID();
        when(store.lock(shop)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> payments.settle(settlement(chargeId, UUID.randomUUID())))
                .isInstanceOf(NoSuchElementException.class);

        when(store.lock(shop)).thenReturn(Optional.of(trialEnded()));
        when(charges.find(shop, chargeId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> payments.settle(settlement(chargeId, UUID.randomUUID())))
                .isInstanceOf(NoSuchElementException.class);

        when(charges.find(shop, chargeId)).thenReturn(Optional.of(charge(chargeId, "OPEN", null)));
        assertThatThrownBy(() -> payments.settle(new Settlement(shop, chargeId, UUID.randomUUID(), 4000, "XOF", NOW)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> payments.settle(new Settlement(shop, chargeId, UUID.randomUUID(), 5000, "EUR", NOW)))
                .isInstanceOf(IllegalArgumentException.class);

        when(store.lock(shop))
                .thenReturn(Optional.of(lifecycle.close(trialEnded()).after()));
        assertThatThrownBy(() -> payments.settle(settlement(chargeId, UUID.randomUUID())))
                .isInstanceOf(IllegalArgumentException.class);
        verify(store, never()).update(any());
    }

    private static void assertReason(Runnable call, Reason reason) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(
                        SubscriptionRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(reason));
    }

    private static long anyLong() {
        return org.mockito.ArgumentMatchers.anyLong();
    }

    private static int anyInt() {
        return org.mockito.ArgumentMatchers.anyInt();
    }
}
