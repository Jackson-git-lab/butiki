package ci.butiki.commerce.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.subscriptions.Lifecycle.Context;
import ci.butiki.commerce.tenancy.Country;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LifecycleTest {

    private static final Instant T0 = Instant.parse("2026-12-17T08:00:00Z");

    private final Lifecycle lifecycle = new Lifecycle(7, 5);
    private final UUID shop = UUID.randomUUID();
    private final UUID owner = UUID.randomUUID();

    private Subscription trial() {
        return lifecycle.start(shop, owner, Country.CI, "ESSENTIEL", true, T0, 14);
    }

    private static Context at(Instant now, boolean paymentAvailable, Duration downtime) {
        return new Context(now, paymentAvailable, 1, (from, to) -> downtime);
    }

    private static Context at(Instant now) {
        return at(now, true, Duration.ZERO);
    }

    /** Un abonnement actif dont la période payée finit à {@code end}. */
    private Subscription active(Instant end) {
        Subscription s = trial();
        s = lifecycle.pay(s, end.minus(Duration.ofDays(30)), 1).after();
        Subscription fixed = s.copy();
        fixed.currentPeriodEnd = end;
        fixed.nextActionAt = end;
        return fixed;
    }

    @Test
    void aNewShopHasFourteenDaysOfTrial() {
        Subscription s = trial();

        assertThat(s.status).isEqualTo(SubscriptionStatus.TRIALING);
        assertThat(s.trialEndsAt).isEqualTo(T0.plus(Duration.ofDays(14)));
        assertThat(s.nextActionAt).isEqualTo(s.trialEndsAt);
        assertThat(s.trialGranted).isTrue();
    }

    @Test
    void theNextShopOfTheOwnerHasNoTrial() {
        Subscription s = lifecycle.start(shop, owner, Country.CI, "ESSENTIEL", false, T0, 14);

        assertThat(s.status).isEqualTo(SubscriptionStatus.TRIAL_ENDED);
        assertThat(s.trialGranted).isFalse();
        assertThat(s.nextActionAt).isNull();
        assertThat(lifecycle.advance(s, at(T0.plus(Duration.ofDays(400))))).isEmpty();
    }

    @Test
    void nothingHappensBeforeTheDate() {
        assertThat(lifecycle.advance(trial(), at(T0.plus(Duration.ofDays(13))))).isEmpty();
    }

    @Test
    void theTrialEndsWhenThePaymentIsPossible() {
        Subscription s = trial();

        Transition t = lifecycle.advance(s, at(s.trialEndsAt)).orElseThrow();

        assertThat(t.after().status).isEqualTo(SubscriptionStatus.TRIAL_ENDED);
        assertThat(t.type()).isEqualTo("TRIAL_ENDED");
        assertThat(t.after().nextActionAt).isNull();
    }

    @Test
    void theTrialIsExtendedWhileNoPaymentMethodExists() {
        Subscription s = trial();
        Instant now = s.trialEndsAt.plus(Duration.ofHours(3));

        Transition t = lifecycle.advance(s, at(now, false, Duration.ZERO)).orElseThrow();

        assertThat(t.after().status).isEqualTo(SubscriptionStatus.TRIALING);
        assertThat(t.type()).as("report de date, pas de ligne au journal").isNull();
        assertThat(t.after().nextActionAt).isEqualTo(now.plus(Lifecycle.TRIAL_RECHECK));
    }

    @Test
    void anOverduePeriodStartsTheGraceWithoutPausingTheShop() {
        Instant end = T0.plus(Duration.ofDays(30));
        Subscription s = active(end);

        Transition t = lifecycle.advance(s, at(end.plusSeconds(1))).orElseThrow();

        assertThat(t.after().status).isEqualTo(SubscriptionStatus.PAST_DUE);
        assertThat(t.after().graceEndsAt).isEqualTo(end.plus(Duration.ofDays(7)));
        assertThat(t.after().nextActionAt).isEqualTo(t.after().graceEndsAt);
        assertThat(t.after().pausedAt).isNull();
    }

    @Test
    void aCreditedPeriodCoversTheDueDate() {
        Instant end = T0.plus(Duration.ofDays(30));
        Subscription s = active(end);
        s.creditPeriods = 1;

        Transition t = lifecycle.advance(s, at(end)).orElseThrow();

        assertThat(t.after().status).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(t.after().creditPeriods).isZero();
        assertThat(t.after().currentPeriodStart).isEqualTo(end);
        assertThat(t.after().currentPeriodEnd).isEqualTo(Lifecycle.addMonths(end, 1, Country.CI));
        assertThat(t.type()).isEqualTo("CREDIT_USED");
    }

    @Test
    void theShopIsPausedAtTheEndOfTheGrace() {
        Instant end = T0.plus(Duration.ofDays(30));
        Subscription pastDue =
                lifecycle.advance(active(end), at(end)).orElseThrow().after();
        Instant graceEnd = pastDue.graceEndsAt;

        assertThat(lifecycle.advance(pastDue, at(graceEnd.minusSeconds(1)))).isEmpty();
        Transition t = lifecycle.advance(pastDue, at(graceEnd)).orElseThrow();

        assertThat(t.after().status).isEqualTo(SubscriptionStatus.PAUSED);
        assertThat(t.after().pausedAt).isEqualTo(graceEnd);
        assertThat(t.after().nextActionAt).isNull();
    }

    @Test
    void aLateRunReachesTheSameStateStepByStep() {
        Instant end = T0.plus(Duration.ofDays(30));
        Instant muchLater = end.plus(Duration.ofDays(60));
        Subscription s = active(end);
        Context context = at(muchLater);

        Subscription current = s;
        int steps = 0;
        while (true) {
            var next = lifecycle.advance(current, context);
            if (next.isEmpty()) {
                break;
            }
            current = next.get().after();
            steps++;
        }

        assertThat(steps).isEqualTo(2);
        assertThat(current.status).isEqualTo(SubscriptionStatus.PAUSED);
    }

    @Test
    void aPaymentOutageOfMoreThanAnHourExtendsTheGraceInsteadOfPausing() {
        Instant end = T0.plus(Duration.ofDays(30));
        Subscription pastDue =
                lifecycle.advance(active(end), at(end)).orElseThrow().after();
        Instant graceEnd = pastDue.graceEndsAt;
        Duration outage = Duration.ofHours(5);

        Transition t = lifecycle.advance(pastDue, at(graceEnd, true, outage)).orElseThrow();

        assertThat(t.after().status).isEqualTo(SubscriptionStatus.PAST_DUE);
        assertThat(t.type()).isEqualTo("GRACE_EXTENDED");
        assertThat(t.after().graceEndsAt).isEqualTo(graceEnd.plus(outage));

        // Même panne comptée à nouveau : rien de plus à prolonger, la pause a lieu.
        Transition next = lifecycle
                .advance(t.after(), at(t.after().graceEndsAt, true, outage))
                .orElseThrow();
        assertThat(next.after().status).isEqualTo(SubscriptionStatus.PAUSED);
    }

    @Test
    void aShortOutageDoesNotDelayThePause() {
        Instant end = T0.plus(Duration.ofDays(30));
        Subscription pastDue =
                lifecycle.advance(active(end), at(end)).orElseThrow().after();

        Transition t = lifecycle
                .advance(pastDue, at(pastDue.graceEndsAt, true, Duration.ofMinutes(45)))
                .orElseThrow();

        assertThat(t.after().status).isEqualTo(SubscriptionStatus.PAUSED);
    }

    @Test
    void payingDuringTheTrialStartsThePeriodAtThePaymentDate() {
        Instant paid = T0.plus(Duration.ofDays(3));

        Subscription s = lifecycle.pay(trial(), paid, 1).after();

        assertThat(s.status).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(s.currentPeriodStart).isEqualTo(paid);
        assertThat(s.currentPeriodEnd).isEqualTo(Lifecycle.addMonths(paid, 1, Country.CI));
        assertThat(s.nextActionAt)
                .as("le renouvellement s'ouvre 5 jours avant la fin")
                .isEqualTo(s.currentPeriodEnd.minus(Duration.ofDays(5)));
        assertThat(s.trialEndsAt).as("payer met fin à l'essai").isEqualTo(paid);
    }

    /** Un abonnement actif tel que le planifie un paiement : le prochain pas est l'ouverture du renouvellement. */
    private Subscription paidAt(Instant paid) {
        return lifecycle.pay(trial(), paid, 1).after();
    }

    @Test
    void theRenewalOpensFiveDaysBeforeTheEndThenWaitsForTheEnd() {
        Subscription s = paidAt(T0);
        Instant opening = s.currentPeriodEnd.minus(Duration.ofDays(5));

        assertThat(lifecycle.advance(s, at(opening.minusSeconds(1)))).isEmpty();
        Transition t = lifecycle.advance(s, at(opening)).orElseThrow();

        assertThat(t.type()).isEqualTo(Lifecycle.RENEWAL_OPENED);
        assertThat(t.after().status).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(t.after().nextActionAt).isEqualTo(s.currentPeriodEnd);
        assertThat(lifecycle.advance(t.after(), at(opening.plus(Duration.ofDays(1)))))
                .isEmpty();
        assertThat(lifecycle
                        .advance(t.after(), at(s.currentPeriodEnd))
                        .orElseThrow()
                        .after()
                        .status)
                .isEqualTo(SubscriptionStatus.PAST_DUE);
    }

    @Test
    void noRenewalIsOpenedWhenACreditedPeriodCoversItOrPaymentIsUnavailable() {
        Subscription credited = paidAt(T0);
        credited.creditPeriods = 1;
        Instant opening = credited.nextActionAt;

        Transition covered = lifecycle.advance(credited, at(opening)).orElseThrow();
        Transition unavailable =
                lifecycle.advance(paidAt(T0), at(opening, false, Duration.ZERO)).orElseThrow();

        assertThat(covered.type()).isNull();
        assertThat(covered.after().nextActionAt).isEqualTo(credited.currentPeriodEnd);
        assertThat(unavailable.type()).isNull();
    }

    @Test
    void aLateRunStillOpensTheRenewalBeforeTheEnd() {
        Subscription s = paidAt(T0);
        Context late = at(s.currentPeriodEnd.plus(Duration.ofDays(1)));

        Transition first = lifecycle.advance(s, late).orElseThrow();
        Transition second = lifecycle.advance(first.after(), late).orElseThrow();

        assertThat(first.type()).isEqualTo(Lifecycle.RENEWAL_OPENED);
        assertThat(second.after().status).isEqualTo(SubscriptionStatus.PAST_DUE);
    }

    @Test
    void payingDuringTheGraceContinuesFromTheEndOfThePreviousPeriod() {
        Instant end = T0.plus(Duration.ofDays(30));
        Subscription pastDue =
                lifecycle.advance(active(end), at(end)).orElseThrow().after();

        Subscription s = lifecycle.pay(pastDue, end.plus(Duration.ofDays(4)), 1).after();

        assertThat(s.status).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(s.currentPeriodStart).as("pas de jour offert").isEqualTo(end);
        assertThat(s.graceEndsAt).isNull();
    }

    @Test
    void payingInAdvanceLosesNoDay() {
        Instant end = T0.plus(Duration.ofDays(30));
        Subscription s = active(end);

        Subscription paid = lifecycle.pay(s, end.minus(Duration.ofDays(10)), 1).after();

        assertThat(paid.currentPeriodStart).isEqualTo(end);
        assertThat(paid.currentPeriodEnd).isEqualTo(Lifecycle.addMonths(end, 1, Country.CI));
    }

    @Test
    void payingAfterThePauseStartsAtThePaymentDateAndLiftsThePause() {
        Instant end = T0.plus(Duration.ofDays(30));
        Subscription pastDue =
                lifecycle.advance(active(end), at(end)).orElseThrow().after();
        Subscription paused = lifecycle
                .advance(pastDue, at(pastDue.graceEndsAt))
                .orElseThrow()
                .after();
        Instant paid = paused.pausedAt.plus(Duration.ofDays(20));

        Subscription s = lifecycle.pay(paused, paid, 1).after();

        assertThat(s.status).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(s.currentPeriodStart).isEqualTo(paid);
        assertThat(s.pausedAt).isNull();
        assertThat(s.graceExtension).isEqualTo(Duration.ZERO);
    }

    @Test
    void theEndOfMonthFallsOnTheLastDay() {
        Instant jan31 = Instant.parse("2027-01-31T10:00:00Z");

        assertThat(Lifecycle.addMonths(jan31, 1, Country.CI)).isEqualTo(Instant.parse("2027-02-28T10:00:00Z"));
        assertThat(Lifecycle.addMonths(Instant.parse("2028-01-31T10:00:00Z"), 1, Country.CI))
                .isEqualTo(Instant.parse("2028-02-29T10:00:00Z"));
    }

    @Test
    void aClosedShopHasNothingLeftToDo() {
        Transition t = lifecycle.close(active(T0.plus(Duration.ofDays(30))));

        assertThat(t.after().status).isEqualTo(SubscriptionStatus.CLOSED);
        assertThat(t.after().nextActionAt).isNull();
    }

    @Test
    void onlyActiveAndPastDueShopsCanBePublished() {
        for (SubscriptionStatus status : SubscriptionStatus.values()) {
            boolean expected = status == SubscriptionStatus.ACTIVE || status == SubscriptionStatus.PAST_DUE;
            assertThat(status.allowsPublication()).as(status.name()).isEqualTo(expected);
        }
        assertThat(SubscriptionStatus.TRIALING.hasPaidPlan()).isFalse();
        assertThat(SubscriptionStatus.PAUSED.hasPaidPlan()).isTrue();
    }

    @Test
    void aReopenedShopKeepsItsPaidPeriod() {
        Subscription closed =
                lifecycle.close(active(T0.plus(Duration.ofDays(20)))).after();
        assertThat(closed.status).isEqualTo(SubscriptionStatus.CLOSED);
        assertThat(closed.nextActionAt).isNull();

        Subscription s = lifecycle.reopen(closed, T0.plus(Duration.ofDays(10))).after();

        assertThat(s.status).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(s.nextActionAt).isNotNull();
    }

    @Test
    void aShopReopenedAfterItsPeriodIsPausedWithoutANewGrace() {
        Subscription closed =
                lifecycle.close(active(T0.plus(Duration.ofDays(5)))).after();

        Subscription s = lifecycle.reopen(closed, T0.plus(Duration.ofDays(10))).after();

        assertThat(s.status).isEqualTo(SubscriptionStatus.PAUSED);
        assertThat(s.graceEndsAt).isNull();
    }

    @Test
    void aNeverPaidShopReopensOnItsRemainingTrial() {
        Subscription closed = lifecycle.close(trial()).after();

        assertThat(lifecycle.reopen(closed, T0.plus(Duration.ofDays(3))).after().status)
                .isEqualTo(SubscriptionStatus.TRIALING);
        assertThat(lifecycle.reopen(closed, T0.plus(Duration.ofDays(30))).after().status)
                .isEqualTo(SubscriptionStatus.TRIAL_ENDED);
    }
}
