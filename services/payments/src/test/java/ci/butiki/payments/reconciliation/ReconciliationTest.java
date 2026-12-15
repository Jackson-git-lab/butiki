package ci.butiki.payments.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.payments.TestcontainersConfiguration;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Les écarts d'une boutique ressortent du rapprochement ; la base est partagée, on compare donc avant et après. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ReconciliationTest {

    @Autowired
    Reconciliation reconciliation;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MeterRegistry meters;

    @Test
    void feesPaymentsWithoutOrderAndBlockedMoneyAreCounted() {
        ReconciliationReport before = reconciliation.run();
        UUID shopId = UUID.randomUUID();
        // Frais prélevés au-dessus de ceux attendus (411) ; l'autre paiement est conforme.
        payment(shopId, 411 + 40, "SUCCEEDED");
        payment(shopId, 411, "SUCCEEDED");
        payment(shopId, 411, "AMOUNT_MISMATCH");
        // Un paiement réussi ni reversé ni remboursé depuis plus d'une heure, et un autre reversé.
        UUID paid = payment(shopId, 411, "SUCCEEDED");
        jdbc.update("update payments.payments set updated_at = now() - interval '2 hours' where id = ?", paid);
        UUID withPayout = payment(shopId, 411, "SUCCEEDED");
        jdbc.update("update payments.payments set updated_at = now() - interval '2 hours' where id = ?", withPayout);
        jdbc.update("""
                insert into payments.payouts (shop_id, id, payment_id, order_id, order_number, amount, currency,
                    status, blocked_reason)
                select shop_id, gen_random_uuid(), id, order_id, order_number, merchant_amount, currency, 'BLOCKED',
                    'COMPLIANCE_REQUIRED'
                from payments.payments where id = ?
                """, withPayout);

        ReconciliationReport after = reconciliation.run();

        assertThat(after.feesOver() - before.feesOver()).isEqualTo(1);
        assertThat(after.feeGap() - before.feeGap()).isEqualTo(40);
        assertThat(after.amountMismatches() - before.amountMismatches()).isEqualTo(1);
        assertThat(after.orphanPayments() - before.orphanPayments()).isEqualTo(1);
        assertThat(after.payoutsBlocked() - before.payoutsBlocked()).isEqualTo(1);
        assertThat(after.anomalies()).isTrue();
        assertThat(reconciliation.last()).isEqualTo(after);
    }

    @Test
    void theFiguresAreExposedForGrafana() {
        reconciliation.run();

        for (String name : new String[] {
            "fees.over",
            "fees.gap",
            "payments.orphan",
            "payments.mismatch",
            "payouts.blocked",
            "payouts.stuck",
            "refunds.blocked",
            "refunds.stuck",
            "last.run"
        }) {
            assertThat(meters.find("butiki.payments.reconciliation." + name).gauge())
                    .as(name)
                    .isNotNull();
        }
        assertThat(meters.find("butiki.payments.dlq")
                        .tag("queue", "payments.order-paid.dlq")
                        .gauge())
                .isNotNull();
    }

    private UUID payment(UUID shopId, long providerFee, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into payments.payments (shop_id, id, order_id, order_number, attempt, method, currency,
                    merchant_amount, fee_amount, gross_amount, collection_rate_bps, payout_rate_bps, shop_host,
                    reference, status, deadline_at, expires_at, provider_fee_amount)
                values (?, ?, ?, 'CA-0001', 1, 'WAVE', 'XOF', 10000, 411, 10411, 250, 150, 'chez-awa.butiki.ci',
                    ?, ?, now(), now(), ?)
                """, shopId, id, UUID.randomUUID(), "P" + id, status, providerFee);
        return id;
    }
}
