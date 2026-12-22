package ci.butiki.payments.risk;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Évalue les règles pour une observation déjà écrite. Chaque règle est un comptage sur une fenêtre courte, appuyé sur
 * un index ; aucun calcul ne parcourt l'historique d'une boutique. Les compteurs d'un déclenchement sont exactement ce
 * qui est montré à l'équipe.
 */
class RiskRules {

    private final RiskStore store;
    private final RiskProperties props;

    RiskRules(RiskStore store, RiskProperties props) {
        this.store = store;
        this.props = props;
    }

    /** @param payerHash empreinte du numéro du payeur, pour les événements d'un paiement ou d'un remboursement */
    List<RiskHit> evaluate(RiskEvent e, String payerHash) {
        List<RiskHit> hits = new ArrayList<>();
        Instant at = e.occurredAt();
        String phone = e.phoneHash();
        switch (e.kind()) {
            case ORDER_CREATED -> {
                phoneBurst(e, phone, at, hits);
                phoneMultiShop(e, phone, at, hits);
                ipBurst(e, at, hits);
                nameVariance(e, phone, at, hits);
                amountOutlier(e, hits);
            }
            case PAYMENT_FAILED -> paymentFailures(e, phone, at, hits);
            case PAYMENT_CONFIRMED -> {
                payerMismatch(e, phone, payerHash, hits);
                newShopVolume(e, at, hits);
            }
            case ORDER_CANCELLED -> codCancelled(e, phone, at, hits);
            case ORDER_REFUNDED -> {
                refundSeries(e, at, hits);
                payerRefunded(e, payerHash, at, hits);
            }
        }
        return hits;
    }

    private void phoneBurst(RiskEvent e, String phone, Instant at, List<RiskHit> hits) {
        RiskRule rule = RiskRule.PHONE_BURST;
        if (phone == null || !props.enabled(rule)) {
            return;
        }
        long n = store.ordersByPhone(e.shopId(), phone, from(at, rule), at);
        if (n >= props.threshold(rule)) {
            hits.add(order(rule, e, props.points(rule), counters(rule, "orders", n)));
        }
    }

    private void phoneMultiShop(RiskEvent e, String phone, Instant at, List<RiskHit> hits) {
        RiskRule rule = RiskRule.PHONE_MULTI_SHOP;
        if (phone == null || !props.enabled(rule)) {
            return;
        }
        long shops = store.shopsByPhone(phone, from(at, rule), at);
        if (shops >= props.multiShopStrongThreshold()) {
            hits.add(order(rule, e, props.multiShopStrongPoints(), counters(rule, "shops", shops)));
        } else if (shops >= props.threshold(rule)) {
            hits.add(order(rule, e, props.points(rule), counters(rule, "shops", shops)));
        }
    }

    /** Sans empreinte d'adresse (champ facultatif de l'événement), la règle est inactive. */
    private void ipBurst(RiskEvent e, Instant at, List<RiskHit> hits) {
        RiskRule rule = RiskRule.IP_BURST;
        if (e.ipHash() == null || !props.enabled(rule)) {
            return;
        }
        RiskStore.Count c = store.ordersByIp(e.ipHash(), from(at, rule), at);
        if (c.count() >= props.threshold(rule) && c.distinct() >= props.ipDistinctPhones()) {
            Map<String, Object> d = counters(rule, "orders", c.count());
            d.put("distinctPhones", c.distinct());
            d.put("minDistinctPhones", props.ipDistinctPhones());
            hits.add(order(rule, e, props.points(rule), d));
        }
    }

    private void nameVariance(RiskEvent e, String phone, Instant at, List<RiskHit> hits) {
        RiskRule rule = RiskRule.NAME_VARIANCE;
        if (phone == null || e.nameHash() == null || !props.enabled(rule)) {
            return;
        }
        long names = store.distinctNamesByPhone(phone, from(at, rule), at);
        if (names >= props.threshold(rule)) {
            hits.add(order(rule, e, props.points(rule), counters(rule, "names", names)));
        }
    }

    private void amountOutlier(RiskEvent e, List<RiskHit> hits) {
        RiskRule rule = RiskRule.AMOUNT_OUTLIER;
        if (e.amount() == null || e.currency() == null || !props.enabled(rule)) {
            return;
        }
        store.shopStats(e.shopId(), e.currency())
                .filter(s -> s.paidCount() >= props.outlierMinPaid() && s.median() > 0)
                .filter(s -> e.amount() > (long) props.threshold(rule) * s.median())
                .ifPresent(s -> {
                    Map<String, Object> d = new LinkedHashMap<>();
                    d.put("amount", e.amount());
                    d.put("median", s.median());
                    d.put("multiple", props.threshold(rule));
                    d.put("paidOrders", s.paidCount());
                    hits.add(order(rule, e, props.points(rule), d));
                });
    }

    /** Échecs réels (pas les expirations) sur le même numéro, ou sur la même commande. */
    private void paymentFailures(RiskEvent e, String phone, Instant at, List<RiskHit> hits) {
        RiskRule rule = RiskRule.PAYMENT_FAILURES;
        if ("EXPIRED".equals(e.reason()) || !props.enabled(rule)) {
            return;
        }
        Instant from = from(at, rule);
        long byOrder = store.failuresByOrder(e.shopId(), e.orderId(), from, at);
        long byPhone = phone == null ? 0 : store.failuresByPhone(phone, from, at);
        long n = Math.max(byOrder, byPhone);
        if (n >= props.threshold(rule)) {
            hits.add(order(rule, e, props.points(rule), counters(rule, "failures", n)));
        }
    }

    private void payerMismatch(RiskEvent e, String phone, String payerHash, List<RiskHit> hits) {
        RiskRule rule = RiskRule.PAYER_MISMATCH;
        if (phone == null || payerHash == null || phone.equals(payerHash) || !props.enabled(rule)) {
            return;
        }
        hits.add(order(rule, e, props.points(rule), counters(rule, "mismatches", 1)));
    }

    /**
     * Compte de paiement prêt depuis peu et volume inhabituel : beaucoup de commandes payées en 24 h, ou un montant
     * au-dessus du p99 des volumes quotidiens des boutiques de la même devise.
     */
    private void newShopVolume(RiskEvent e, Instant at, List<RiskHit> hits) {
        RiskRule rule = RiskRule.NEW_SHOP_VOLUME;
        if (e.currency() == null || !props.enabled(rule)) {
            return;
        }
        Optional<Instant> ready = store.readySince(e.shopId());
        if (ready.isEmpty() || ready.get().isBefore(at.minus(props.newShopAge()))) {
            return;
        }
        RiskStore.Count paid = store.paidByShop(e.shopId(), e.currency(), from(at, rule), at);
        Long p99 = store.shopStats(e.shopId(), e.currency())
                .map(RiskStore.ShopStats::p99Daily)
                .orElse(null);
        boolean manyOrders = paid.count() >= props.threshold(rule);
        boolean bigVolume = p99 != null && paid.distinct() > p99;
        if (manyOrders || bigVolume) {
            Map<String, Object> d = counters(rule, "paidOrders", paid.count());
            d.put("amount", paid.distinct());
            if (p99 != null) {
                d.put("p99DailyAmount", p99);
            }
            d.put("accountAgeDays", Duration.between(ready.get(), at).toDays());
            hits.add(shop(rule, e, props.points(rule), d));
        }
    }

    /** Annulations de commandes payées à la livraison : au moins le seuil, sur au moins deux boutiques. */
    private void codCancelled(RiskEvent e, String phone, Instant at, List<RiskHit> hits) {
        RiskRule rule = RiskRule.COD_CANCELLED;
        if (phone == null || !"CASH_ON_DELIVERY".equals(e.paymentMethod()) || !props.enabled(rule)) {
            return;
        }
        RiskStore.Count c = store.codCancellationsByPhone(phone, from(at, rule), at);
        if (c.count() >= props.threshold(rule) && c.distinct() >= 2) {
            Map<String, Object> d = counters(rule, "cancellations", c.count());
            d.put("shops", c.distinct());
            hits.add(order(rule, e, props.points(rule), d));
        }
    }

    /** Trois remboursements en 24 h, ou plus d'un cinquième des commandes payées sur 7 jours (avec un minimum). */
    private void refundSeries(RiskEvent e, Instant at, List<RiskHit> hits) {
        RiskRule rule = RiskRule.REFUND_SERIES;
        if (!props.enabled(rule)) {
            return;
        }
        long day = store.countByShop(e.shopId(), RiskEvent.Kind.ORDER_REFUNDED, from(at, rule), at);
        Instant weekStart = at.minus(props.refundRatioWindow());
        long week = store.countByShop(e.shopId(), RiskEvent.Kind.ORDER_REFUNDED, weekStart, at);
        long paid = store.countByShop(e.shopId(), RiskEvent.Kind.PAYMENT_CONFIRMED, weekStart, at);
        boolean series = day >= props.threshold(rule);
        boolean ratio = paid >= props.refundRatioMinPaid() && week * 100 > paid * props.refundRatioPercent();
        if (series || ratio) {
            Map<String, Object> d = counters(rule, "refunds", day);
            d.put("refundsInRatioWindow", week);
            d.put("paidInRatioWindow", paid);
            d.put("ratioPercent", props.refundRatioPercent());
            hits.add(shop(rule, e, props.points(rule), d));
        }
    }

    private void payerRefunded(RiskEvent e, String payerHash, Instant at, List<RiskHit> hits) {
        RiskRule rule = RiskRule.PAYER_REFUNDED;
        if (payerHash == null || !props.enabled(rule)) {
            return;
        }
        long n = store.refundsByPayer(payerHash, from(at, rule), at);
        if (n >= props.threshold(rule)) {
            hits.add(order(rule, e, props.points(rule), counters(rule, "refunds", n)));
        }
    }

    private Instant from(Instant at, RiskRule rule) {
        return at.minus(props.window(rule));
    }

    private Map<String, Object> counters(RiskRule rule, String name, long value) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put(name, value);
        d.put("threshold", props.threshold(rule));
        d.put("windowSeconds", props.window(rule).toSeconds());
        return d;
    }

    private static RiskHit order(RiskRule rule, RiskEvent e, int points, Map<String, Object> details) {
        return new RiskHit(rule, SubjectType.ORDER, e.orderId(), points, details);
    }

    private static RiskHit shop(RiskRule rule, RiskEvent e, int points, Map<String, Object> details) {
        return new RiskHit(rule, SubjectType.SHOP, e.shopId(), points, details);
    }
}
