package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.commerce.TestcontainersConfiguration;
import ci.butiki.commerce.tenancy.ShopContext;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Prise et restitution des utilisations d'un code promo, avec PostgreSQL réel : plafond total, plafond par client,
 * annulation qui rend l'utilisation une seule fois, paiement en retard qui la reprend sans revérifier les plafonds.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class PromoRedemptionsTest {

    private static final String PHONE = "+2250700000001";

    @Autowired
    PromoRedemptions redemptions;

    @Autowired
    Orders orders;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transactions;

    private final UUID shopId = UUID.randomUUID();

    @Test
    void theTotalCapStopsTheNextOrderAndACancellationGivesTheUseBackOnce() {
        UUID code = insertCode(2, null);
        UUID first = placeAndRedeem(code, PHONE);
        placeAndRedeem(code, "+2250700000002");
        assertThat(usedCount(code)).isEqualTo(2);

        assertThatThrownBy(() -> placeAndRedeem(code, "+2250700000003"))
                .isInstanceOfSatisfying(
                        PromoRejectedException.class,
                        e -> assertThat(e.problem().reason()).isEqualTo(PromoProblem.Reason.EXHAUSTED));
        // Le refus a tout annulé : ni commande, ni utilisation prise.
        assertThat(usedCount(code)).isEqualTo(2);

        release(first);
        release(first);
        assertThat(usedCount(code)).isEqualTo(1);
        assertThat(releasedAt(first)).isNotNull();

        placeAndRedeem(code, "+2250700000003");
        assertThat(usedCount(code)).isEqualTo(2);
    }

    @Test
    void anOrderWithoutCodeReleasesNothing() {
        UUID code = insertCode(2, null);
        placeAndRedeem(code, PHONE);

        release(UUID.randomUUID());

        assertThat(usedCount(code)).isEqualTo(1);
    }

    @Test
    void theCapPerCustomerCountsOnlyTheUsesStillHeld() {
        UUID code = insertCode(null, 1);
        UUID first = placeAndRedeem(code, PHONE);

        assertThatThrownBy(() -> placeAndRedeem(code, PHONE))
                .isInstanceOfSatisfying(
                        PromoRejectedException.class,
                        e -> assertThat(e.problem().reason()).isEqualTo(PromoProblem.Reason.CUSTOMER_LIMIT));
        // Un autre client n'est pas gêné ; le refus n'a pas gardé d'utilisation.
        placeAndRedeem(code, "+2250700000002");
        assertThat(usedCount(code)).isEqualTo(2);

        release(first);
        placeAndRedeem(code, PHONE);
        assertThat(usedCount(code)).isEqualTo(2);
    }

    @Test
    void aLatePaymentTakesTheUseBackWithoutCheckingTheCaps() {
        UUID code = insertCode(1, 1);
        UUID expired = placeAndRedeem(code, PHONE);
        release(expired);
        // Pendant ce temps, la place est reprise par une autre commande du même client.
        placeAndRedeem(code, PHONE);
        assertThat(usedCount(code)).isEqualTo(1);

        resume(expired);
        resume(expired);

        // Le client a payé : le plafond est dépassé, sans erreur, et une seule fois.
        assertThat(usedCount(code)).isEqualTo(2);
        assertThat(releasedAt(expired)).isNull();
    }

    private UUID insertCode(Integer maxUses, Integer maxUsesPerCustomer) {
        UUID id = UUID.randomUUID();
        inShop(() -> transactions.execute(tx -> jdbc.update(
                """
                insert into orders.promo_codes
                    (shop_id, id, code, kind, percent_off, currency, max_uses, max_uses_per_customer)
                values (?, ?, ?, 'PERCENT', 10, 'XOF', ?, ?)
                """, shopId, id, "T" + id.toString().substring(0, 8).toUpperCase(), maxUses, maxUsesPerCustomer)));
        return id;
    }

    /** Commande et prise de l'utilisation dans la même transaction, comme à la commande réelle. */
    private UUID placeAndRedeem(UUID code, String phone) {
        return inShop(() -> transactions.execute(tx -> {
            Order order = orders.place(new NewOrder(
                    String.valueOf(System.nanoTime()),
                    PaymentMethod.CASH_ON_DELIVERY,
                    new Customer(null, phone, "Awa"),
                    List.of(new OrderLine(UUID.randomUUID(), null, "Pagne wax", null, 2, 5_000)),
                    0,
                    Currency.getInstance("XOF")));
            redemptions.redeem(order.getId(), code, phone, 0);
            return order.getId();
        }));
    }

    private void release(UUID orderId) {
        inShop(() -> transactions.execute(tx -> {
            redemptions.release(orderId);
            return null;
        }));
    }

    private void resume(UUID orderId) {
        inShop(() -> transactions.execute(tx -> {
            redemptions.resume(orderId);
            return null;
        }));
    }

    private int usedCount(UUID code) {
        return inShop(() -> transactions.execute(tx -> jdbc.queryForObject(
                "select used_count from orders.promo_codes where shop_id = ? and id = ?",
                Integer.class,
                shopId,
                code)));
    }

    private Object releasedAt(UUID orderId) {
        return inShop(() -> transactions.execute(tx -> jdbc.queryForObject(
                "select released_at from orders.promo_code_redemptions where shop_id = ? and order_id = ?",
                Object.class,
                shopId,
                orderId)));
    }

    private <T> T inShop(Supplier<T> work) {
        return ShopContext.run(shopId, work);
    }
}
