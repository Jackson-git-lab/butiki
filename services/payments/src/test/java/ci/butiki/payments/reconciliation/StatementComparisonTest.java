package ci.butiki.payments.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import ci.butiki.payments.jeko.Money;
import ci.butiki.payments.jeko.OperationStatus;
import ci.butiki.payments.jeko.StatementLine;
import ci.butiki.payments.jeko.StatementLine.Movement;
import ci.butiki.payments.reconciliation.StatementComparison.Expected;
import ci.butiki.payments.reconciliation.StatementGap.Kind;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class StatementComparisonTest {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");
    private static final Instant SETTLED = NOW.minus(Duration.ofHours(2));
    private static final Instant SINCE = NOW.minus(Duration.ofDays(7));
    private static final Instant YESTERDAY = NOW.minus(Duration.ofDays(1));

    @Test
    void matchingMovementsRaiseNothing() {
        // L'encaissement se retrouve par sa transaction même sans référence.
        assertThat(gaps(
                        List.of(
                                line("t1", Movement.PAYMENT, OperationStatus.SUCCESS, 1000, null),
                                line("t2", Movement.TRANSFER, OperationStatus.SUCCESS, 900, "R1"),
                                line("t3", Movement.TRANSFER, OperationStatus.ERROR, 900, "R0")),
                        List.of(
                                expected(Movement.PAYMENT, "P1", "t1", true, 1000),
                                expected(Movement.TRANSFER, "R1", null, true, 900),
                                expected(Movement.TRANSFER, "R0", null, false, 900))))
                .isEmpty();
    }

    @Test
    void eachDifferenceIsNamed() {
        var gaps = gaps(
                List.of(
                        line("t1", Movement.TRANSFER, OperationStatus.SUCCESS, 500, "inconnue"),
                        line("t2", Movement.PAYMENT, OperationStatus.SUCCESS, 1000, "P-echoue"),
                        line("t3", Movement.PAYMENT, OperationStatus.SUCCESS, 990, "P-montant"),
                        line("t4", Movement.TRANSFER, OperationStatus.ERROR, 700, "R-refuse"),
                        line("t5", Movement.TRANSFER, OperationStatus.SUCCESS, 800, "R-double"),
                        line("t6", Movement.TRANSFER, OperationStatus.SUCCESS, 800, "R-double")),
                List.of(
                        expected(Movement.PAYMENT, "P-echoue", null, false, 1000),
                        expected(Movement.PAYMENT, "P-montant", null, true, 1000),
                        expected(Movement.TRANSFER, "R-refuse", null, true, 700),
                        expected(Movement.TRANSFER, "R-double", null, true, 800),
                        expected(Movement.TRANSFER, "R-absent", null, true, 300)));

        assertThat(gaps)
                .extracting(StatementGap::kind, StatementGap::key)
                .containsExactlyInAnyOrder(
                        tuple(Kind.UNKNOWN_HERE, "t1"),
                        tuple(Kind.NOT_SUCCEEDED_HERE, "P-echoue"),
                        tuple(Kind.AMOUNT, "P-montant"),
                        tuple(Kind.NOT_SUCCEEDED_AT_PROVIDER, "R-refuse"),
                        tuple(Kind.DUPLICATE, "t6"),
                        tuple(Kind.MISSING_AT_PROVIDER, "R-absent"));
    }

    @Test
    void recentMovementsAndThoseBeforeTheStatementAreNotJudged() {
        var recent =
                new StatementLine("t1", Movement.PAYMENT, OperationStatus.SUCCESS, new Money(1000, "XOF"), "P1", NOW);
        var tooOld = new Expected(Movement.TRANSFER, "R1", null, true, 1, "XOF", SINCE.minusSeconds(1));
        var justSent = new Expected(Movement.TRANSFER, "R2", null, true, 1, "XOF", NOW);

        assertThat(gaps(List.of(recent), List.of(tooOld, justSent))).isEmpty();
    }

    private static List<StatementGap> gaps(List<StatementLine> lines, List<Expected> expected) {
        return StatementComparison.gaps(lines, expected, SETTLED, SINCE);
    }

    private static StatementLine line(
            String id, Movement movement, OperationStatus status, long amount, String reference) {
        return new StatementLine(id, movement, status, new Money(amount, "XOF"), reference, YESTERDAY);
    }

    private static Expected expected(
            Movement movement, String reference, String transactionId, boolean moved, long amount) {
        return new Expected(movement, reference, transactionId, moved, amount, "XOF", YESTERDAY);
    }
}
