package ci.butiki.commerce.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.commerce.tenancy.Country;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SubscriptionStoreTest {

    private static final Instant NOW = Instant.parse("2026-12-17T08:00:00Z");

    private final FakeJdbc jdbc = new FakeJdbc();
    private final SubscriptionStore store = new SubscriptionStore(jdbc);
    private final Plans plans = new Plans(jdbc);
    private final Charges charges = new Charges(jdbc);
    private final UUID shop = UUID.randomUUID();
    private final UUID owner = UUID.randomUUID();

    private Map<String, Object> row() {
        Map<String, Object> row = new HashMap<>();
        row.put("shop_id", shop);
        row.put("owner_account_id", owner);
        row.put("country", "CI");
        row.put("plan_code", "ESSENTIEL");
        row.put("status", "PAST_DUE");
        row.put("trial_granted", true);
        row.put("grace_extension_seconds", 3600L);
        row.put("credit_periods", 1);
        row.put("version", 4L);
        row.put("current_period_end", Timestamp.from(NOW));
        row.put("grace_ends_at", Timestamp.from(NOW.plus(Duration.ofDays(7))));
        return row;
    }

    @Test
    void aRowBecomesASubscription() {
        jdbc.rows = List.of(row());

        Subscription s = store.find(shop).orElseThrow();

        assertThat(s.country).isEqualTo(Country.CI);
        assertThat(s.status).isEqualTo(SubscriptionStatus.PAST_DUE);
        assertThat(s.graceExtension).isEqualTo(Duration.ofHours(1));
        assertThat(s.currentPeriodEnd).isEqualTo(NOW);
        assertThat(s.trialEndsAt).isNull();
        assertThat(s.creditPeriods).isEqualTo(1);
        assertThat(s.version).isEqualTo(4);
        assertThat(store.lock(shop)).isPresent();
        assertThat(store.lockIfFree(shop)).isPresent();
        assertThat(jdbc.sql.get(1)).endsWith("for update");
        assertThat(jdbc.sql.get(2)).endsWith("for update skip locked");
    }

    @Test
    void noRowMeansNoSubscription() {
        assertThat(store.find(shop)).isEmpty();
        assertThat(store.lockIfFree(shop)).isEmpty();
    }

    @Test
    void insertWritesEveryColumn() {
        Subscription s = new Lifecycle(7, 5).start(shop, owner, Country.CI, "ESSENTIEL", true, NOW, 14);

        store.insert(s);

        assertThat(jdbc.arguments.get(0)).contains(shop, owner, "CI", "ESSENTIEL", "TRIALING", true);
        assertThat(jdbc.arguments.get(0)).hasSize(14);
    }

    @Test
    void updateRefusesAStaleVersion() {
        Subscription s = new Lifecycle(7, 5).start(shop, owner, Country.CI, "ESSENTIEL", true, NOW, 14);

        store.update(s);
        jdbc.updated = 0;

        assertThat(jdbc.arguments.get(0)).contains(shop);
        assertThatThrownBy(() -> store.update(s)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void readsAndJournalHelpers() {
        jdbc.list = List.of(shop);
        assertThat(store.dueShopIds(NOW, 10)).containsExactly(shop);

        jdbc.scalar = true;
        assertThat(store.ownerHasTrial(owner)).isTrue();
        jdbc.scalar = null;
        assertThat(store.ownerHasTrial(owner)).isFalse();

        store.lockOwner(owner);
        store.appendEvent(
                shop, "PAID", SubscriptionStatus.TRIALING, SubscriptionStatus.ACTIVE, Map.of("a", "b"), "SYSTEM");
        store.appendEvent(shop, "TRIAL_STARTED", null, SubscriptionStatus.TRIALING, Map.of(), "SYSTEM");

        assertThat(jdbc.arguments.get(jdbc.arguments.size() - 2)).contains("{\"a\":\"b\"}", "TRIALING", "ACTIVE");
    }

    @Test
    void plansAndPricesAreRead() {
        Map<String, Object> plan = new HashMap<>();
        plan.put("code", "ESSENTIEL");
        plan.put("name", "Essentiel");
        plan.put("max_products", 200);
        plan.put("max_staff", null);
        plan.put("period_months", 1);
        plan.put("feature", "PROMO_CODES");
        jdbc.rows = List.of(plan);

        Plans.Plan found = plans.find("ESSENTIEL").orElseThrow();
        assertThat(found.maxProducts()).isEqualTo(200);
        assertThat(found.maxStaff()).isNull();
        assertThat(found.features()).containsExactly("PROMO_CODES");
        assertThat(plans.active()).hasSize(1);

        jdbc.list = List.of(5000L);
        assertThat(plans.price("ESSENTIEL", "XOF", NOW)).contains(5000L);
        jdbc.list = List.of();
        assertThat(plans.price("ESSENTIEL", "UGX", NOW)).isEmpty();
    }

    @Test
    void chargesAreReadAndManualOnesAreInsertedAsPaid() {
        Map<String, Object> open = new HashMap<>();
        open.put("id", shop);
        open.put("period_start", Timestamp.from(NOW));
        open.put("period_end", Timestamp.from(NOW.plus(Duration.ofDays(30))));
        open.put("merchant_amount", 5000L);
        open.put("fee_amount", 153L);
        open.put("gross_amount", 5153L);
        open.put("currency", "XOF");
        jdbc.rows = List.of(open);

        Optional<Charges.Open> charge = charges.open(shop);
        assertThat(charge.orElseThrow().grossAmount()).isEqualTo(5153);

        jdbc.scalar = true;
        assertThat(charges.hasPaid(shop)).isTrue();

        UUID id = charges.insertManualPaid(
                shop, "ESSENTIEL", NOW, NOW.plus(Duration.ofDays(30)), true, 5000, "XOF", NOW, "note");
        assertThat(id).isNotNull();
        assertThat(jdbc.arguments.get(jdbc.arguments.size() - 1)).contains("FIRST", "XOF", "note");
    }
}
