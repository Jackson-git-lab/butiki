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

import ci.butiki.commerce.subscriptions.Plans.Plan;
import ci.butiki.commerce.subscriptions.SubscriptionRejectedException.Reason;
import ci.butiki.commerce.tenancy.CatalogUsage;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.PlanLimits;
import ci.butiki.commerce.tenancy.ShopCreated;
import ci.butiki.commerce.tenancy.ShopPause;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

class SubscriptionsTest {

    private static final Instant NOW = Instant.parse("2026-12-17T08:00:00Z");
    private static final Plan ESSENTIEL = new Plan("ESSENTIEL", "Essentiel", 200, null, 1);

    private final SubscriptionStore store = mock(SubscriptionStore.class);
    private final Plans plans = mock(Plans.class);
    private final Charges charges = mock(Charges.class);
    private final Invoices invoices = mock(Invoices.class);
    private final ShopPause shopPause = mock(ShopPause.class);
    private final PaymentOutages outages = mock(PaymentOutages.class);
    private final SubscriptionProperties properties = new SubscriptionProperties(
            14, 7, 5, "k", "k", Map.of(Country.CI, new SubscriptionProperties.Terms("XOF", 150, 150, 100, 2_000_000)));
    private final Lifecycle lifecycle = new Lifecycle(7, 5);
    private final UUID shop = UUID.randomUUID();
    private final UUID owner = UUID.randomUUID();
    private Subscriptions subscriptions;

    @BeforeEach
    void setUp() {
        subscriptions = new Subscriptions(
                store,
                plans,
                charges,
                invoices,
                properties,
                outages,
                shopPause,
                Clock.fixed(NOW, ZoneOffset.UTC),
                mock(PlatformTransactionManager.class));
        when(plans.find("ESSENTIEL")).thenReturn(Optional.of(ESSENTIEL));
        when(plans.price(eq("ESSENTIEL"), eq("XOF"), any())).thenReturn(Optional.of(5000L));
        when(outages.downtime(any(), any(), any())).thenReturn(Duration.ZERO);
    }

    private Subscription active(Instant end) {
        Subscription s = lifecycle
                .pay(
                        lifecycle.start(shop, owner, Country.CI, "ESSENTIEL", true, NOW, 14),
                        end.minus(Duration.ofDays(30)),
                        1)
                .after();
        s.currentPeriodEnd = end;
        s.nextActionAt = end;
        return s;
    }

    @Test
    void theFirstShopOfAnOwnerGetsATrial() {
        subscriptions.on(new ShopCreated(shop, owner, Country.CI));

        var saved = org.mockito.ArgumentCaptor.forClass(Subscription.class);
        verify(store).lockOwner(owner);
        verify(store).insert(saved.capture());
        assertThat(saved.getValue().status).isEqualTo(SubscriptionStatus.TRIALING);
        assertThat(saved.getValue().trialEndsAt).isEqualTo(NOW.plus(Duration.ofDays(14)));
        verify(store)
                .appendEvent(
                        eq(shop), eq("TRIAL_STARTED"), any(), eq(SubscriptionStatus.TRIALING), anyMap(), eq("SYSTEM"));
    }

    @Test
    void theNextShopOfTheSameOwnerHasNoTrial() {
        when(store.ownerHasTrial(owner)).thenReturn(true);

        subscriptions.on(new ShopCreated(shop, owner, Country.CI));

        verify(store)
                .appendEvent(
                        eq(shop),
                        eq("CREATED_WITHOUT_TRIAL"),
                        any(),
                        eq(SubscriptionStatus.TRIAL_ENDED),
                        anyMap(),
                        eq("SYSTEM"));
    }

    @Test
    void anOverdueSubscriptionIsPausedAndTheShopWithIt() {
        Subscription s = active(NOW.minus(Duration.ofDays(9)));
        when(store.dueShopIds(NOW, 100)).thenReturn(List.of(shop), List.of());
        when(store.lockIfFree(shop)).thenReturn(Optional.of(s));

        int changed = subscriptions.processDue(100);

        assertThat(changed).isEqualTo(1);
        var after = org.mockito.ArgumentCaptor.forClass(Subscription.class);
        verify(store).update(after.capture());
        assertThat(after.getValue().status).isEqualTo(SubscriptionStatus.PAUSED);
        verify(shopPause).pause(eq(shop), any());
        verify(store)
                .appendEvent(
                        eq(shop),
                        eq("PAST_DUE"),
                        eq(SubscriptionStatus.ACTIVE),
                        eq(SubscriptionStatus.PAST_DUE),
                        anyMap(),
                        eq("SYSTEM"));
        verify(store)
                .appendEvent(
                        eq(shop),
                        eq("PAUSED"),
                        eq(SubscriptionStatus.PAST_DUE),
                        eq(SubscriptionStatus.PAUSED),
                        anyMap(),
                        eq("SYSTEM"));
    }

    @Test
    void fiveDaysBeforeTheEndTheRenewalChargeIsOpenedWithoutAnyPaymentRequest() {
        Instant end = NOW.plus(Duration.ofDays(5));
        Subscription s = active(end);
        s.nextActionAt = NOW;
        when(store.dueShopIds(NOW, 100)).thenReturn(List.of(shop), List.of());
        when(store.lockIfFree(shop)).thenReturn(Optional.of(s));
        when(charges.open(shop))
                .thenReturn(
                        Optional.empty(),
                        Optional.of(new Charges.Open(
                                UUID.randomUUID(),
                                end,
                                end.plus(Duration.ofDays(30)),
                                5000,
                                153,
                                5153,
                                "XOF",
                                "ESSENTIEL",
                                150,
                                150)));
        when(charges.hasPaid(shop)).thenReturn(true);

        assertThat(subscriptions.processDue(100)).isEqualTo(1);

        var after = org.mockito.ArgumentCaptor.forClass(Subscription.class);
        verify(store).update(after.capture());
        assertThat(after.getValue().status).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(after.getValue().nextActionAt).isEqualTo(end);
        verify(charges)
                .insertOpen(
                        eq(shop),
                        eq("ESSENTIEL"),
                        eq(end),
                        any(),
                        eq(false),
                        eq("XOF"),
                        eq(5000L),
                        eq(153L),
                        eq(150),
                        eq(150));
        verify(store)
                .appendEvent(
                        eq(shop),
                        eq("RENEWAL_OPENED"),
                        eq(SubscriptionStatus.ACTIVE),
                        eq(SubscriptionStatus.ACTIVE),
                        anyMap(),
                        eq("SYSTEM"));
    }

    @Test
    void noRenewalChargeIsOpenedWhenACreditedPeriodCoversTheNextOne() {
        Subscription s = active(NOW.plus(Duration.ofDays(5)));
        s.nextActionAt = NOW;
        s.creditPeriods = 1;
        when(store.dueShopIds(NOW, 100)).thenReturn(List.of(shop), List.of());
        when(store.lockIfFree(shop)).thenReturn(Optional.of(s));

        subscriptions.processDue(100);

        verify(charges, never())
                .insertOpen(any(), any(), any(), any(), anyBoolean(), any(), anyLong(), anyLong(), anyInt(), anyInt());
    }

    @Test
    void aShopLockedByAnotherInstanceIsSkipped() {
        when(store.dueShopIds(NOW, 100)).thenReturn(List.of(shop));
        when(store.lockIfFree(shop)).thenReturn(Optional.empty());

        assertThat(subscriptions.processDue(100)).isZero();
        verify(store, never()).update(any());
    }

    @Test
    void aFailingShopDoesNotStopTheOthers() {
        UUID other = UUID.randomUUID();
        when(store.dueShopIds(NOW, 100)).thenReturn(List.of(shop, other));
        when(store.lockIfFree(shop)).thenThrow(new IllegalStateException("base"));
        Subscription s = active(NOW.minus(Duration.ofDays(1)));
        when(store.lockIfFree(other)).thenReturn(Optional.of(s));

        assertThat(subscriptions.processDue(100)).isEqualTo(1);
    }

    @Test
    void aTrialWithoutPaymentMethodIsOnlyPostponedWithoutJournal() {
        Subscription s =
                lifecycle.start(shop, owner, Country.UG, "ESSENTIEL", true, NOW.minus(Duration.ofDays(20)), 14);
        when(store.dueShopIds(NOW, 100)).thenReturn(List.of(shop));
        when(store.lockIfFree(shop)).thenReturn(Optional.of(s));

        assertThat(subscriptions.processDue(100)).isEqualTo(1);

        verify(store).update(any());
        verify(store, never()).appendEvent(any(), anyString(), any(), any(), anyMap(), anyString());
        verify(shopPause, never()).pause(any(), any());
    }

    @Test
    void anOfflinePeriodActivatesAndLiftsThePause() {
        Subscription paused = lifecycle
                .advance(
                        lifecycle
                                .advance(
                                        active(NOW.minus(Duration.ofDays(9))),
                                        new Lifecycle.Context(NOW, true, 1, (a, b) -> Duration.ZERO))
                                .orElseThrow()
                                .after(),
                        new Lifecycle.Context(NOW, true, 1, (a, b) -> Duration.ZERO))
                .orElseThrow()
                .after();
        when(store.lock(shop)).thenReturn(Optional.of(paused));
        UUID chargeId = UUID.randomUUID();
        when(charges.hasPaid(shop)).thenReturn(true);
        when(charges.insertManualPaid(any(), any(), any(), any(), anyBoolean(), anyLong(), anyString(), any(), any()))
                .thenReturn(chargeId);

        Subscription result = subscriptions.activateManually(shop, 5000, " Virement ", "admin");

        assertThat(result.status).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(result.currentPeriodStart).isEqualTo(NOW);
        verify(shopPause).resume(shop);
        verify(invoices)
                .issue(
                        eq(shop),
                        eq(Country.CI),
                        eq(chargeId),
                        eq(null),
                        eq(false),
                        eq("Essentiel"),
                        eq(NOW),
                        any(),
                        eq(5000L),
                        eq(0L),
                        eq("XOF"));
        verify(charges)
                .insertManualPaid(
                        eq(shop),
                        eq("ESSENTIEL"),
                        eq(NOW),
                        any(),
                        eq(false),
                        eq(5000L),
                        eq("XOF"),
                        eq(NOW),
                        eq("Virement"));
        verify(store)
                .appendEvent(
                        eq(shop),
                        eq("PAID"),
                        eq(SubscriptionStatus.PAUSED),
                        eq(SubscriptionStatus.ACTIVE),
                        anyMap(),
                        eq("admin"));
    }

    @Test
    void anOfflinePeriodIsRefusedForAnInvalidAmountAnUnknownOrClosedShop() {
        assertThatThrownBy(() -> subscriptions.activateManually(shop, -1, null, "a"))
                .isInstanceOfSatisfying(
                        SubscriptionRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.INVALID_MANUAL_PERIOD));
        assertThatThrownBy(() -> subscriptions.activateManually(shop, 1, "x".repeat(201), "a"))
                .isInstanceOf(SubscriptionRejectedException.class);
        when(store.lock(shop)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> subscriptions.activateManually(shop, 1, null, "a"))
                .isInstanceOfSatisfying(
                        SubscriptionRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.NOT_FOUND));
        Subscription closed =
                lifecycle.close(active(NOW.plus(Duration.ofDays(5)))).after();
        when(store.lock(shop)).thenReturn(Optional.of(closed));
        assertThatThrownBy(() -> subscriptions.activateManually(shop, 1, null, "a"))
                .isInstanceOfSatisfying(
                        SubscriptionRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.CLOSED));
    }

    @Test
    void theQuoteHasTheFeesAndIsEmptyWithoutPriceOrPaymentTerms() {
        var quote = subscriptions.quote("ESSENTIEL", Country.CI).orElseThrow();

        assertThat(quote.amount()).isEqualTo(5000);
        assertThat(quote.charge().payableAmount()).isEqualTo(5153);
        assertThat(subscriptions.quote("ESSENTIEL", Country.SN))
                .as("pas de conditions de paiement")
                .isEmpty();
        when(plans.price(eq("ESSENTIEL"), eq("XOF"), any())).thenReturn(Optional.empty());
        assertThat(subscriptions.quote("ESSENTIEL", Country.CI))
                .as("pas de prix")
                .isEmpty();
    }

    @Test
    void theAccessGateAndLimitsFollowTheStatus() {
        var access = new SubscriptionAccess(store, plans);
        Subscription activeSub = active(NOW.plus(Duration.ofDays(5)));
        Subscription trial = lifecycle.start(shop, owner, Country.CI, "ESSENTIEL", true, NOW, 14);

        when(store.find(shop)).thenReturn(Optional.of(activeSub));
        assertThat(access.allowsPublication(shop)).isTrue();
        assertThat(access.forShop(shop))
                .hasValueSatisfying(l -> assertThat(l.maxProducts()).isEqualTo(200));

        when(store.find(shop)).thenReturn(Optional.of(trial));
        assertThat(access.allowsPublication(shop)).isFalse();
        assertThat(access.forShop(shop)).isEmpty();

        when(store.find(shop)).thenReturn(Optional.empty());
        assertThat(access.allowsPublication(shop)).isFalse();
    }

    @Test
    void theViewGathersStatusPricingAndQuotas() {
        Subscription s = active(NOW.plus(Duration.ofDays(5)));
        when(store.find(shop)).thenReturn(Optional.of(s));
        when(charges.open(shop)).thenReturn(Optional.empty());
        CatalogUsage catalog = mock(CatalogUsage.class);
        when(catalog.products(shop)).thenReturn(new CatalogUsage.ProductUsage(12, 200));
        var views = new SubscriptionViews(
                subscriptions, plans, charges, catalog, mock(PlanLimits.class), Clock.fixed(NOW, ZoneOffset.UTC));

        SubscriptionResponse view = views.of(shop);

        assertThat(view.status()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(view.publishable()).isTrue();
        assertThat(view.paymentAvailable()).isTrue();
        assertThat(view.pricing().grossAmount()).isEqualTo(5153);
        assertThat(view.openCharge()).isNull();
        assertThat(view.quotas().products().used()).isEqualTo(12);

        when(store.find(shop)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> views.of(shop)).isInstanceOf(SubscriptionRejectedException.class);
    }

    @Test
    void thePublicPlansListThePriceOfTheCountryAndRefuseAnUnknownOne() {
        when(plans.active()).thenReturn(List.of(ESSENTIEL));
        var controller = new PublicPlanController(plans, subscriptions, Clock.fixed(NOW, ZoneOffset.UTC));

        PublicPlan ci = controller.plans("ci").get(0);
        assertThat(ci.available()).isTrue();
        assertThat(ci.grossAmount()).isEqualTo(5153);
        PublicPlan sn = controller.plans("SN").get(0);
        assertThat(sn.available()).isTrue();
        assertThat(sn.grossAmount()).isNull();
        assertThatThrownBy(() -> controller.plans("XX"))
                .isInstanceOfSatisfying(
                        SubscriptionRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.INVALID_COUNTRY));
    }

    @Test
    void theManualPeriodControllerRequiresAnAmount() {
        var controller = new ManualPeriodController(subscriptions);
        var jwt = org.springframework.security.oauth2.jwt.Jwt.withTokenValue("t")
                .header("alg", "none")
                .subject("admin")
                .build();

        assertThatThrownBy(() ->
                        controller.activate(shop, new ManualPeriodController.ManualPeriodRequest(null, null), jwt))
                .isInstanceOf(SubscriptionRejectedException.class);
    }

    @Test
    void theSubscriptionRouteAndAManualPeriodAnswerWithTheView() {
        Subscription s = active(NOW.plus(Duration.ofDays(5)));
        when(store.find(shop)).thenReturn(Optional.of(s));
        when(charges.open(shop))
                .thenReturn(Optional.of(new Charges.Open(
                        UUID.randomUUID(), NOW, NOW.plusSeconds(60), 5000, 153, 5153, "XOF", "ESSENTIEL", 150, 150)));
        CatalogUsage catalog = mock(CatalogUsage.class);
        when(catalog.products(shop)).thenReturn(new CatalogUsage.ProductUsage(1, 200));
        var views = new SubscriptionViews(
                subscriptions, plans, charges, catalog, mock(PlanLimits.class), Clock.fixed(NOW, ZoneOffset.UTC));

        ci.butiki.commerce.tenancy.ShopContext.run(shop, () -> {
            var response = new SubscriptionController(views).get(shop);
            assertThat(response.openCharge().grossAmount()).isEqualTo(5153);
        });

        when(store.lock(shop)).thenReturn(Optional.of(s));
        when(charges.insertManualPaid(any(), any(), any(), any(), anyBoolean(), anyLong(), anyString(), any(), any()))
                .thenReturn(UUID.randomUUID());
        var jwt = org.springframework.security.oauth2.jwt.Jwt.withTokenValue("t")
                .header("alg", "none")
                .subject("admin")
                .build();
        var done = new ManualPeriodController(subscriptions)
                .activate(shop, new ManualPeriodController.ManualPeriodRequest(5000L, "x"), jwt);
        assertThat(done.status()).isEqualTo(SubscriptionStatus.ACTIVE);
    }

    private Charges.Open openCharge(long amount, long fee, Instant start) {
        return new Charges.Open(
                UUID.randomUUID(),
                start,
                start.plus(Duration.ofDays(30)),
                amount,
                fee,
                amount + fee,
                "XOF",
                "ESSENTIEL",
                150,
                150);
    }

    @Test
    void anOpenChargeKeepsItsPriceWhenTheTariffChanges() {
        Subscription s = active(NOW.plus(Duration.ofDays(3)));
        Charges.Open open = openCharge(5000, 153, s.currentPeriodEnd);
        when(charges.open(shop)).thenReturn(Optional.of(open));
        when(plans.price(eq("ESSENTIEL"), eq("XOF"), any())).thenReturn(Optional.of(6000L));

        assertThat(subscriptions.ensureOpenCharge(s)).isEqualTo(open);

        verify(charges, never()).cancel(any(), any());
    }

    @Test
    void aReplacedChargeKeepsItsPriceOnlyForTheSamePeriod() {
        Subscription s = active(NOW.plus(Duration.ofDays(3)));
        when(plans.price(eq("ESSENTIEL"), eq("XOF"), any())).thenReturn(Optional.of(6000L));

        // Frais périmés : même prix, frais recalculés.
        Charges.Open stale = openCharge(5000, 1, s.currentPeriodEnd);
        when(charges.open(shop)).thenReturn(Optional.of(stale), Optional.of(openCharge(5000, 153, NOW)));
        subscriptions.ensureOpenCharge(s);
        verify(charges).cancel(shop, stale.id());
        verify(charges)
                .insertOpen(
                        eq(shop),
                        eq("ESSENTIEL"),
                        eq(s.currentPeriodEnd),
                        any(),
                        anyBoolean(),
                        eq("XOF"),
                        eq(5000L),
                        eq(153L),
                        eq(150),
                        eq(150));

        // Autre période : le tarif du jour.
        Charges.Open past = openCharge(5000, 153, NOW.minus(Duration.ofDays(60)));
        when(charges.open(shop)).thenReturn(Optional.of(past), Optional.of(openCharge(6000, 184, NOW)));
        subscriptions.ensureOpenCharge(s);
        verify(charges).cancel(shop, past.id());
        verify(charges)
                .insertOpen(
                        eq(shop),
                        eq("ESSENTIEL"),
                        eq(s.currentPeriodEnd),
                        any(),
                        anyBoolean(),
                        eq("XOF"),
                        eq(6000L),
                        anyLong(),
                        eq(150),
                        eq(150));
    }

    @Test
    void theViewAnnouncesTheNextPrice() {
        Subscription s = active(NOW.plus(Duration.ofDays(5)));
        when(store.find(shop)).thenReturn(Optional.of(s));
        Instant from = NOW.plus(Duration.ofDays(40));
        when(plans.nextPrice("ESSENTIEL", "XOF", NOW)).thenReturn(Optional.of(new Plans.Price("XOF", 6000, from)));
        CatalogUsage catalog = mock(CatalogUsage.class);
        when(catalog.products(shop)).thenReturn(new CatalogUsage.ProductUsage(1, 200));
        var views = new SubscriptionViews(
                subscriptions, plans, charges, catalog, mock(PlanLimits.class), Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(views.of(shop).upcomingPrice()).isEqualTo(new SubscriptionResponse.UpcomingPrice("XOF", 6000, from));
    }

    @Test
    void theConfigurationBuildsTheOutagesAndTheScheduler() {
        var configuration = new SubscriptionsConfiguration();

        assertThat(configuration.paymentOutages(properties)).isInstanceOf(ConfiguredPaymentOutages.class);
        assertThat(configuration.subscriptionScheduler(subscriptions)).isNotNull();
    }

    @Test
    void everyRejectionHasAStableCode() {
        var errors = new SubscriptionErrors();
        for (Reason reason : Reason.values()) {
            var response = errors.rejected(new SubscriptionRejectedException(reason));
            assertThat(response.getBody().getProperties()).containsKey("code");
        }
    }

    @Test
    void theSchedulerSurvivesAFailure() {
        var service = mock(Subscriptions.class);
        when(service.processDue(100))
                .thenThrow(new IllegalStateException("base"))
                .thenReturn(2);
        var scheduler = new SubscriptionScheduler(service);

        scheduler.run();
        scheduler.run();

        verify(service, org.mockito.Mockito.times(2)).processDue(100);
    }
}
