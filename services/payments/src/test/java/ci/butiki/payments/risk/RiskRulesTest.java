package ci.butiki.payments.risk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

/** Une limite par règle : juste sous le seuil, rien ; au seuil, le signal avec ses points et ses compteurs. */
class RiskRulesTest {

    private static final Instant AT = Instant.parse("2026-12-20T10:00:00Z");

    private final RiskStore store = mock(RiskStore.class);
    private final UUID shop = UUID.randomUUID();
    private final UUID order = UUID.randomUUID();

    private static RiskProperties props(Map<String, String> overrides) {
        return new Binder(new MapConfigurationPropertySource(overrides))
                .bindOrCreate("butiki.risk", RiskProperties.class);
    }

    private RiskRules rules() {
        return new RiskRules(store, props(Map.of()));
    }

    private RiskEvent event(RiskEvent.Kind kind, String phone, String ip, String name, Long amount, String reason) {
        return new RiskEvent(
                UUID.randomUUID(),
                kind,
                shop,
                AT,
                order,
                UUID.randomUUID(),
                phone,
                name,
                ip,
                "WAVE",
                reason,
                amount,
                "XOF");
    }

    private List<RiskHit> created(RiskRules rules, String phone, String ip, String name, long amount) {
        return rules.evaluate(event(RiskEvent.Kind.ORDER_CREATED, phone, ip, name, amount, null), null);
    }

    private static List<RiskRule> names(List<RiskHit> hits) {
        return hits.stream().map(RiskHit::rule).toList();
    }

    @Test
    void phoneBurstNeedsThreeOrdersFromTheSameNumberInTheShopWithinAnHour() {
        when(store.ordersByPhone(eq(shop), eq("p"), eq(AT.minus(Duration.ofHours(1))), eq(AT)))
                .thenReturn(2L, 3L);
        assertThat(names(created(rules(), "p", null, null, 100))).doesNotContain(RiskRule.PHONE_BURST);
        List<RiskHit> hits = created(rules(), "p", null, null, 100);
        RiskHit hit = hits.stream()
                .filter(h -> h.rule() == RiskRule.PHONE_BURST)
                .findFirst()
                .orElseThrow();
        assertThat(hit.points()).isEqualTo(10);
        assertThat(hit.subjectType()).isEqualTo(SubjectType.ORDER);
        assertThat(hit.subjectId()).isEqualTo(order);
        assertThat(hit.details()).containsEntry("orders", 3L).containsEntry("threshold", 3);
    }

    @Test
    void phoneMultiShopStartsAtThreeShopsAndWorsensAtFive() {
        when(store.shopsByPhone(eq("p"), any(), eq(AT))).thenReturn(2L, 3L, 4L, 5L);
        assertThat(names(created(rules(), "p", null, null, 100))).doesNotContain(RiskRule.PHONE_MULTI_SHOP);
        assertThat(points(created(rules(), "p", null, null, 100), RiskRule.PHONE_MULTI_SHOP))
                .isEqualTo(25);
        assertThat(points(created(rules(), "p", null, null, 100), RiskRule.PHONE_MULTI_SHOP))
                .isEqualTo(25);
        assertThat(points(created(rules(), "p", null, null, 100), RiskRule.PHONE_MULTI_SHOP))
                .isEqualTo(40);
    }

    @Test
    void ipBurstIsInactiveWithoutAnAddressHash() {
        assertThat(names(created(rules(), "p", null, null, 100))).doesNotContain(RiskRule.IP_BURST);
        org.mockito.Mockito.verify(store, org.mockito.Mockito.never()).ordersByIp(anyString(), any(), any());
    }

    @Test
    void ipBurstNeedsTenOrdersAndFourDistinctNumbers() {
        when(store.ordersByIp(eq("ip"), eq(AT.minus(Duration.ofHours(1))), eq(AT)))
                .thenReturn(new RiskStore.Count(9, 6), new RiskStore.Count(10, 3), new RiskStore.Count(10, 4));
        assertThat(names(created(rules(), "p", "ip", null, 100))).doesNotContain(RiskRule.IP_BURST);
        assertThat(names(created(rules(), "p", "ip", null, 100))).doesNotContain(RiskRule.IP_BURST);
        List<RiskHit> hits = created(rules(), "p", "ip", null, 100);
        assertThat(points(hits, RiskRule.IP_BURST)).isEqualTo(15);
        assertThat(hits.stream()
                        .filter(h -> h.rule() == RiskRule.IP_BURST)
                        .findFirst()
                        .orElseThrow()
                        .details())
                .containsEntry("orders", 10L)
                .containsEntry("distinctPhones", 4L);
    }

    @Test
    void nameVarianceNeedsThreeDistinctNamesInAWeek() {
        when(store.distinctNamesByPhone(eq("p"), eq(AT.minus(Duration.ofDays(7))), eq(AT)))
                .thenReturn(2L, 3L);
        assertThat(names(created(rules(), "p", null, "n", 100))).doesNotContain(RiskRule.NAME_VARIANCE);
        assertThat(points(created(rules(), "p", null, "n", 100), RiskRule.NAME_VARIANCE))
                .isEqualTo(10);
    }

    @Test
    void amountOutlierNeedsTwentyPaidOrdersAndMoreThanFiveTimesTheMedian() {
        when(store.shopStats(shop, "XOF"))
                .thenReturn(
                        Optional.of(new RiskStore.ShopStats(1000, 19, null)),
                        Optional.of(new RiskStore.ShopStats(1000, 20, null)),
                        Optional.of(new RiskStore.ShopStats(1000, 20, null)));
        assertThat(names(created(rules(), null, null, null, 9000))).doesNotContain(RiskRule.AMOUNT_OUTLIER);
        assertThat(names(created(rules(), null, null, null, 5000))).doesNotContain(RiskRule.AMOUNT_OUTLIER);
        assertThat(points(created(rules(), null, null, null, 5001), RiskRule.AMOUNT_OUTLIER))
                .isEqualTo(20);
    }

    @Test
    void paymentFailuresNeedThreeRealFailuresOnTheNumberOrTheOrder() {
        RiskEvent failed = event(RiskEvent.Kind.PAYMENT_FAILED, "p", null, null, null, "DECLINED");
        Instant from = AT.minus(Duration.ofMinutes(30));
        when(store.failuresByOrder(shop, order, from, AT)).thenReturn(2L, 1L, 3L);
        when(store.failuresByPhone("p", from, AT)).thenReturn(2L, 3L, 0L);
        assertThat(rules().evaluate(failed, null)).isEmpty();
        assertThat(points(rules().evaluate(failed, null), RiskRule.PAYMENT_FAILURES))
                .isEqualTo(15);
        assertThat(points(rules().evaluate(failed, null), RiskRule.PAYMENT_FAILURES))
                .isEqualTo(15);
    }

    @Test
    void anExpiredAttemptIsNotAFailure() {
        assertThat(rules().evaluate(event(RiskEvent.Kind.PAYMENT_FAILED, "p", null, null, null, "EXPIRED"), null))
                .isEmpty();
        verifyNoInteractions(store);
    }

    @Test
    void payerMismatchOnlyWhenTheNumbersDiffer() {
        RiskEvent confirmed = event(RiskEvent.Kind.PAYMENT_CONFIRMED, "p", null, null, 100L, null);
        when(store.readySince(shop)).thenReturn(Optional.empty());
        assertThat(rules().evaluate(confirmed, "p")).isEmpty();
        assertThat(rules().evaluate(confirmed, null)).isEmpty();
        List<RiskHit> hits = rules().evaluate(confirmed, "autre");
        assertThat(points(hits, RiskRule.PAYER_MISMATCH)).isEqualTo(5);
    }

    @Test
    void newShopVolumeNeedsARecentAccountAndThirtyPaidOrdersOrAVolumeAboveTheP99() {
        RiskEvent confirmed = event(RiskEvent.Kind.PAYMENT_CONFIRMED, "p", null, null, 100L, null);
        when(store.readySince(shop))
                .thenReturn(
                        Optional.of(AT.minus(Duration.ofDays(15))),
                        Optional.of(AT.minus(Duration.ofDays(13))),
                        Optional.of(AT.minus(Duration.ofDays(13))),
                        Optional.of(AT.minus(Duration.ofDays(13))));
        when(store.paidByShop(eq(shop), eq("XOF"), eq(AT.minus(Duration.ofHours(24))), eq(AT)))
                .thenReturn(
                        new RiskStore.Count(29, 1_000), new RiskStore.Count(30, 1_000), new RiskStore.Count(5, 10_001));
        when(store.shopStats(shop, "XOF"))
                .thenReturn(Optional.empty(), Optional.empty(), Optional.of(new RiskStore.ShopStats(1, 1, 10_000L)));
        // Compte prêt depuis 15 jours : trop ancien.
        assertThat(rules().evaluate(confirmed, null)).isEmpty();
        // 29 payées sans p99 connu : rien.
        assertThat(rules().evaluate(confirmed, null)).isEmpty();
        // 30 payées : signal sur la boutique.
        List<RiskHit> hits = rules().evaluate(confirmed, null);
        RiskHit hit = hits.getFirst();
        assertThat(hit.rule()).isEqualTo(RiskRule.NEW_SHOP_VOLUME);
        assertThat(hit.subjectType()).isEqualTo(SubjectType.SHOP);
        assertThat(hit.subjectId()).isEqualTo(shop);
        assertThat(hit.points()).isEqualTo(40);
        // Peu de commandes mais un montant au-dessus du p99.
        assertThat(points(rules().evaluate(confirmed, null), RiskRule.NEW_SHOP_VOLUME))
                .isEqualTo(40);
    }

    @Test
    void codCancellationsNeedThreeCancellationsOnTwoShops() {
        RiskEvent cancelled = event(RiskEvent.Kind.ORDER_CANCELLED, "p", null, null, null, "CUSTOMER");
        RiskEvent cod = new RiskEvent(
                cancelled.id(),
                cancelled.kind(),
                shop,
                AT,
                order,
                null,
                "p",
                null,
                null,
                "CASH_ON_DELIVERY",
                null,
                null,
                null);
        when(store.codCancellationsByPhone(eq("p"), eq(AT.minus(Duration.ofDays(30))), eq(AT)))
                .thenReturn(new RiskStore.Count(2, 2), new RiskStore.Count(3, 1), new RiskStore.Count(3, 2));
        // Payée en ligne : jamais comptée.
        assertThat(rules().evaluate(cancelled, null)).isEmpty();
        assertThat(rules().evaluate(cod, null)).isEmpty();
        assertThat(rules().evaluate(cod, null)).isEmpty();
        assertThat(points(rules().evaluate(cod, null), RiskRule.COD_CANCELLED)).isEqualTo(15);
    }

    @Test
    void refundSeriesTargetsTheShopAfterThreeRefundsInADay() {
        RiskEvent refunded = event(RiskEvent.Kind.ORDER_REFUNDED, "p", null, null, 100L, null);
        refunds(2, 2, 5);
        assertThat(names(rules().evaluate(refunded, null))).doesNotContain(RiskRule.REFUND_SERIES);
        refunds(3, 3, 5);
        List<RiskHit> hits = rules().evaluate(refunded, null);
        RiskHit hit = hits.stream()
                .filter(h -> h.rule() == RiskRule.REFUND_SERIES)
                .findFirst()
                .orElseThrow();
        assertThat(hit.points()).isEqualTo(30);
        assertThat(hit.subjectType()).isEqualTo(SubjectType.SHOP);
        assertThat(hit.subjectId()).isEqualTo(shop);
    }

    @Test
    void refundSeriesAlsoFiresAboveTwentyPercentOfTenPaidOrdersInAWeek() {
        RiskEvent refunded = event(RiskEvent.Kind.ORDER_REFUNDED, "p", null, null, 100L, null);
        // Exactement 20 % : pas au-dessus.
        refunds(1, 2, 10);
        assertThat(names(rules().evaluate(refunded, null))).doesNotContain(RiskRule.REFUND_SERIES);
        // Plus de 20 %, mais seulement 9 payées : pas assez de recul.
        refunds(1, 3, 9);
        assertThat(names(rules().evaluate(refunded, null))).doesNotContain(RiskRule.REFUND_SERIES);
        refunds(1, 3, 10);
        assertThat(names(rules().evaluate(refunded, null))).contains(RiskRule.REFUND_SERIES);
    }

    private void refunds(long day, long week, long paid) {
        org.mockito.Mockito.reset(store);
        when(store.countByShop(eq(shop), eq(RiskEvent.Kind.ORDER_REFUNDED), any(), eq(AT)))
                .thenAnswer(call ->
                        Duration.between(call.<Instant>getArgument(2), AT).toHours() <= 24 ? day : week);
        when(store.countByShop(eq(shop), eq(RiskEvent.Kind.PAYMENT_CONFIRMED), any(), eq(AT)))
                .thenReturn(paid);
    }

    @Test
    void payerRefundedNeedsTwoRefundsInAWeekAcrossShops() {
        RiskEvent refunded = event(RiskEvent.Kind.ORDER_REFUNDED, null, null, null, 100L, null);
        when(store.countByShop(any(), any(), any(), any())).thenReturn(0L);
        when(store.refundsByPayer(eq("payer"), eq(AT.minus(Duration.ofDays(7))), eq(AT)))
                .thenReturn(1L, 2L);
        assertThat(names(rules().evaluate(refunded, "payer"))).doesNotContain(RiskRule.PAYER_REFUNDED);
        assertThat(points(rules().evaluate(refunded, "payer"), RiskRule.PAYER_REFUNDED))
                .isEqualTo(20);
        assertThat(names(rules().evaluate(refunded, null))).doesNotContain(RiskRule.PAYER_REFUNDED);
    }

    @Test
    void aRuleCanBeTunedOrDisabledByProperties() {
        var tuned = new RiskRules(
                store,
                props(Map.of(
                        "butiki.risk.rules.phone-burst.threshold", "5",
                        "butiki.risk.rules.phone-burst.points", "12",
                        "butiki.risk.rules.phone-burst.window", "2h",
                        "butiki.risk.rules.name-variance.enabled", "false")));
        when(store.ordersByPhone(eq(shop), eq("p"), eq(AT.minus(Duration.ofHours(2))), eq(AT)))
                .thenReturn(4L, 5L);
        assertThat(names(created(tuned, "p", null, "n", 100))).doesNotContain(RiskRule.PHONE_BURST);
        assertThat(points(created(tuned, "p", null, "n", 100), RiskRule.PHONE_BURST))
                .isEqualTo(12);
        org.mockito.Mockito.verify(store, org.mockito.Mockito.never()).distinctNamesByPhone(any(), any(), any());
    }

    @Test
    void levelsFollowTheScore() {
        RiskProperties p = props(Map.of());
        assertThat(p.level(29)).isEqualTo(RiskLevel.NONE);
        assertThat(p.level(30)).isEqualTo(RiskLevel.LOG);
        assertThat(p.level(59)).isEqualTo(RiskLevel.LOG);
        assertThat(p.level(60)).isEqualTo(RiskLevel.MERCHANT);
        assertThat(p.level(79)).isEqualTo(RiskLevel.MERCHANT);
        assertThat(p.level(80)).isEqualTo(RiskLevel.REVIEW);
        assertThat(p.shadow()).isTrue();
        assertThat(p.enabled()).isTrue();
    }

    private static int points(List<RiskHit> hits, RiskRule rule) {
        return hits.stream()
                .filter(h -> h.rule() == rule)
                .findFirst()
                .orElseThrow(() -> new AssertionError(rule + " non déclenchée : " + names(hits)))
                .points();
    }
}
