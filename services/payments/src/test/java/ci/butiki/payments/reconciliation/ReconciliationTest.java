package ci.butiki.payments.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.payments.TestcontainersConfiguration;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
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
        // Un paiement réussi ni reversé ni remboursé depuis plus d'une heure, et un autre reversé. La date est posée à
        // l'insertion : le déclencheur la remettrait à l'heure courante sur une mise à jour.
        payment(shopId, 411, "SUCCEEDED", Duration.ofHours(2));
        UUID withPayout = payment(shopId, 411, "SUCCEEDED", Duration.ofHours(2));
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
    void aTransferIsStuckFromItsAttemptEvenWhenItWasJustReadAgain() {
        ReconciliationReport before = reconciliation.run();
        UUID shopId = UUID.randomUUID();
        UUID refunded = payment(shopId, 411, "SUCCEEDED");
        UUID paidOut = payment(shopId, 411, "SUCCEEDED");
        jdbc.update("""
                insert into payments.refunds (shop_id, id, payment_id, order_id, order_number, amount, currency, mode,
                    cause, status, reference, attempt_started_at, maybe_sent, attempt_count)
                select shop_id, gen_random_uuid(), id, order_id, order_number, merchant_amount, currency,
                    'TRANSFER_FROM_STORE', 'ORDER_REFUNDED', 'UNKNOWN', 'R-' || id, now() - interval '2 hours', true, 1
                from payments.payments where id = ?
                """, refunded);
        jdbc.update("""
                insert into payments.payouts (shop_id, id, payment_id, order_id, order_number, amount, currency,
                    status, attempt_count)
                select shop_id, gen_random_uuid(), id, order_id, order_number, merchant_amount, currency, 'UNKNOWN', 1
                from payments.payments where id = ?
                """, paidOut);
        jdbc.update("""
                insert into payments.payout_attempts (shop_id, payout_id, number, reference, contact_id, amount,
                    status, maybe_sent, created_at)
                select shop_id, id, 1, 'T-' || id, 'contact-1', amount, 'OPEN', true, now() - interval '2 hours'
                from payments.payouts where shop_id = ?
                """, shopId);
        // Une relecture vient d'avoir lieu.
        jdbc.update("update payments.refunds set check_count = 1 where shop_id = ?", shopId);
        jdbc.update("update payments.payouts set check_count = 1 where shop_id = ?", shopId);

        ReconciliationReport after = reconciliation.run();

        assertThat(after.refundsStuck() - before.refundsStuck()).isEqualTo(1);
        assertThat(after.payoutsStuck() - before.payoutsStuck()).isEqualTo(1);
    }

    @Test
    void subscriptionMoneyNotSweptToButikiIsCountedAfterTwoDays() {
        ReconciliationReport before = reconciliation.run();
        UUID shopId = UUID.randomUUID();
        subscription(shopId, Duration.ofHours(49));
        subscription(shopId, Duration.ofHours(10));
        UUID swept = subscription(shopId, Duration.ofHours(49));
        UUID payoutId = UUID.randomUUID();
        jdbc.update("""
                insert into payments.platform_payouts (id, country, business_day, chunk, amount, currency, status,
                    blocked_reason)
                values (?, 'CI', date '2020-01-01', 1, 10000, 'XOF', 'BLOCKED', 'COMPLIANCE_REQUIRED')
                """, payoutId);
        jdbc.update("""
                insert into payments.platform_payout_items (payout_id, shop_id, payment_id, amount)
                values (?, ?, ?, 10000)
                """, payoutId, shopId, swept);
        UUID stuckId = UUID.randomUUID();
        jdbc.update("""
                insert into payments.platform_payouts (id, country, business_day, chunk, amount, currency, status)
                values (?, 'CI', date '2020-01-02', 1, 10000, 'XOF', 'UNKNOWN')
                """, stuckId);
        jdbc.update("""
                insert into payments.platform_payout_attempts (payout_id, number, reference, contact_id, amount,
                    status, maybe_sent, created_at)
                values (?, 1, 'B-' || ?::text, 'contact-1', 10000, 'OPEN', true, now() - interval '2 hours')
                """, stuckId, stuckId);

        // Un virement jamais payé trois jours après sa création, et un payé : seul le premier est en retard.
        jdbc.update("""
                insert into payments.platform_payouts (id, country, business_day, chunk, amount, currency, status,
                    created_at)
                values (gen_random_uuid(), 'CI', date '2020-01-03', 1, 10000, 'XOF', 'PENDING',
                    now() - interval '3 days'),
                       (gen_random_uuid(), 'CI', date '2020-01-04', 1, 10000, 'XOF', 'PAID_OUT',
                    now() - interval '3 days')
                """);

        ReconciliationReport after = reconciliation.run();

        assertThat(after.platformPayoutsLate() - before.platformPayoutsLate()).isEqualTo(1);
        assertThat(after.platformUnswept() - before.platformUnswept()).isEqualTo(1);
        assertThat(after.platformPayoutsBlocked() - before.platformPayoutsBlocked())
                .isEqualTo(1);
        assertThat(after.platformPayoutsStuck() - before.platformPayoutsStuck()).isEqualTo(1);
        assertThat(after.anomalies()).isTrue();
    }

    @Test
    void aHeldButikiContactIsSeenAtOnceWithoutWaitingForTheDailyRun() {
        var gauge = meters.find("butiki.payments.reconciliation.platform.contact.held")
                .gauge();
        double before = gauge.value();
        jdbc.update("delete from payments.platform_accounts where country = 'ZZ'");
        jdbc.update("""
                insert into payments.platform_accounts (country, payout_contact_id, payout_number_hash,
                    payouts_hold_until)
                values ('ZZ', 'contact-zz', 'h', now() + interval '1 day')
                """);
        try {
            assertThat(gauge.value() - before).isEqualTo(1);
            jdbc.update("update payments.platform_accounts set payouts_hold_until = now() - interval '1 second'"
                    + " where country = 'ZZ'");
            assertThat(gauge.value()).isEqualTo(before);
        } finally {
            jdbc.update("delete from payments.platform_accounts where country = 'ZZ'");
        }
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
            "platform.unswept",
            "platform.payouts.blocked",
            "platform.payouts.stuck",
            "platform.payouts.late",
            "platform.contact.held",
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
        return payment(shopId, providerFee, status, Duration.ZERO);
    }

    private UUID payment(UUID shopId, long providerFee, String status, Duration age) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into payments.payments (shop_id, id, order_id, order_number, attempt, method, currency,
                    merchant_amount, fee_amount, gross_amount, collection_rate_bps, payout_rate_bps, shop_host,
                    reference, status, deadline_at, expires_at, provider_fee_amount, updated_at)
                values (?, ?, ?, 'CA-0001', 1, 'WAVE', 'XOF', 10000, 411, 10411, 250, 150, 'chez-awa.butiki.ci',
                    ?, ?, now(), now(), ?, now() - make_interval(secs => ?))
                """, shopId, id, UUID.randomUUID(), "P" + id, status, providerFee, age.toSeconds());
        return id;
    }

    private UUID subscription(UUID shopId, Duration age) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into payments.payments (shop_id, id, purpose, platform_country, order_id, order_number, attempt,
                    method, currency, merchant_amount, fee_amount, gross_amount, collection_rate_bps, payout_rate_bps,
                    shop_host, reference, status, deadline_at, expires_at, updated_at)
                values (?, ?, 'SUBSCRIPTION', 'CI', ?, 'Essentiel', 1, 'WAVE', 'XOF', 10000, 300, 10300, 150, 150,
                    'pro.butiki.ci', ?, 'SUCCEEDED', now(), now(), now() - make_interval(secs => ?))
                """, shopId, id, UUID.randomUUID(), "S" + id, age.toSeconds());
        return id;
    }
}
