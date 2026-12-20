package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.orders.PromoProblem.Reason;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PromoPricingTest {

    private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");
    private static final Instant BEFORE = NOW.minusSeconds(3_600);
    private static final Instant AFTER = NOW.plusSeconds(3_600);

    private final UUID shopId = UUID.randomUUID();

    @ParameterizedTest
    @CsvSource({
        // sous-total, pourcentage, remise attendue : toujours arrondi vers le bas
        "10000, 10, 1000",
        "999, 10, 99",
        "1, 50, 0",
        "199, 33, 65",
        "5000, 100, 5000",
        "9223372036854775807, 100, 9223372036854775807"
    })
    void aPercentageIsRoundedDown(long subtotal, int percent, long expected) {
        assertThat(PromoPricing.discount(percent(percent, null), subtotal)).isEqualTo(expected);
    }

    @Test
    void thePercentageDiscountIsCapped() {
        assertThat(PromoPricing.discount(percent(50, 3_000L), 10_000)).isEqualTo(3_000);
        assertThat(PromoPricing.discount(percent(10, 3_000L), 10_000)).isEqualTo(1_000);
    }

    @Test
    void aFixedAmountNeverExceedsTheSubtotal() {
        assertThat(PromoPricing.discount(fixed(2_000), 10_000)).isEqualTo(2_000);
        assertThat(PromoPricing.discount(fixed(50_000), 10_000)).isEqualTo(10_000);
    }

    @Test
    void theMinimumIsMeasuredOnTheSubtotalBeforeTheDiscount() {
        PromoCode code = code(PromoKind.FIXED, null, 1_000L, null, "XOF", 0, 20_000L, BEFORE, null, true);

        var below = PromoPricing.evaluate(code, 19_999, "XOF", NOW);
        assertThat(below.problem()).isEqualTo(new PromoProblem(Reason.MIN_NOT_REACHED, 20_000L));
        assertThat(below.discountAmount()).isZero();

        var reached = PromoPricing.evaluate(code, 20_000, "XOF", NOW);
        assertThat(reached.isApplied()).isTrue();
        assertThat(reached.discountAmount()).isEqualTo(1_000);
    }

    @Test
    void amountsInHundredthsAreHandledLikeAnyOtherUnit() {
        // Gambie : montants en bututs (centièmes de dalasi) ; la règle ne dépend d'aucun pays.
        PromoCode code = code(PromoKind.PERCENT, 15, null, null, "GMD", 0, 0, BEFORE, null, true);

        var priced = PromoPricing.evaluate(code, 12_345, "GMD", NOW);

        assertThat(priced.discountAmount()).isEqualTo(1_851);
    }

    @Test
    void aCodeInAnotherCurrencyIsTreatedLikeAnUnknownOne() {
        PromoCode code = code(PromoKind.PERCENT, 10, null, null, "XOF", 0, 0, BEFORE, null, true);

        assertThat(PromoPricing.evaluate(code, 10_000, "GMD", NOW).problem())
                .isEqualTo(PromoProblem.of(Reason.INVALID));
    }

    @Test
    void anInactiveCodeLooksUnknown() {
        PromoCode code = code(PromoKind.PERCENT, 10, null, null, "XOF", 0, 0, BEFORE, null, false);

        assertThat(PromoPricing.evaluate(code, 10_000, "XOF", NOW).problem())
                .isEqualTo(PromoProblem.of(Reason.INVALID));
    }

    @Test
    void datesAndUsesAreChecked() {
        var notStarted = code(PromoKind.PERCENT, 10, null, null, "XOF", 0, 0, AFTER, null, true);
        var expired = code(PromoKind.PERCENT, 10, null, null, "XOF", 0, 0, BEFORE.minusSeconds(60), BEFORE, true);
        var endsNow = code(PromoKind.PERCENT, 10, null, null, "XOF", 0, 0, BEFORE, NOW, true);
        var exhausted = code(PromoKind.PERCENT, 10, null, 1, "XOF", 1, 0, BEFORE, null, true);

        assertThat(reason(notStarted)).isEqualTo(Reason.NOT_STARTED);
        assertThat(reason(expired)).isEqualTo(Reason.EXPIRED);
        assertThat(reason(endsNow)).isEqualTo(Reason.EXPIRED);
        assertThat(reason(exhausted)).isEqualTo(Reason.EXHAUSTED);
    }

    @Test
    void theCodeIsNormalizedBeforeTheLookup() {
        assertThat(PromoPricing.normalize("  bienvenue-10 ")).contains("BIENVENUE-10");
        assertThat(PromoPricing.normalize("   ")).isEmpty();
        assertThat(PromoPricing.normalize(null)).isEmpty();
    }

    @Test
    void theStatusSeenByTheMerchant() {
        assertThat(code(PromoKind.FIXED, null, 1L, null, "XOF", 0, 0, BEFORE, null, true)
                        .statusAt(NOW))
                .isEqualTo(PromoCode.Status.ACTIVE);
        assertThat(code(PromoKind.FIXED, null, 1L, null, "XOF", 0, 0, AFTER, null, true)
                        .statusAt(NOW))
                .isEqualTo(PromoCode.Status.SCHEDULED);
        assertThat(code(PromoKind.FIXED, null, 1L, null, "XOF", 0, 0, BEFORE.minusSeconds(60), BEFORE, true)
                        .statusAt(NOW))
                .isEqualTo(PromoCode.Status.EXPIRED);
        assertThat(code(PromoKind.FIXED, null, 1L, null, "XOF", 0, 0, BEFORE, null, false)
                        .statusAt(NOW))
                .isEqualTo(PromoCode.Status.INACTIVE);
    }

    private Reason reason(PromoCode code) {
        return PromoPricing.evaluate(code, 10_000, "XOF", NOW).problem().reason();
    }

    private PromoCode percent(int percent, Long cap) {
        return code(PromoKind.PERCENT, percent, null, null, "XOF", 0, 0, BEFORE, null, true, cap);
    }

    private PromoCode fixed(long amount) {
        return code(PromoKind.FIXED, null, amount, null, "XOF", 0, 0, BEFORE, null, true);
    }

    private PromoCode code(
            PromoKind kind,
            Integer percent,
            Long amount,
            Integer maxUses,
            String currency,
            int used,
            long min,
            Instant startsAt,
            Instant endsAt,
            boolean active) {
        return code(kind, percent, amount, maxUses, currency, used, min, startsAt, endsAt, active, null);
    }

    private PromoCode code(
            PromoKind kind,
            Integer percent,
            Long amount,
            Integer maxUses,
            String currency,
            int used,
            long min,
            Instant startsAt,
            Instant endsAt,
            boolean active,
            Long cap) {
        PromoCode code = new PromoCode(
                shopId,
                currency,
                new PromoCode.Terms("CODE-TEST", kind, percent, amount, cap, min, startsAt, endsAt, maxUses, null),
                active);
        // Le compteur n'est écrit que par la base : le test le pose directement.
        try {
            var field = PromoCode.class.getDeclaredField("usedCount");
            field.setAccessible(true);
            field.setInt(code, used);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return code;
    }
}
