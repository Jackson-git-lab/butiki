package ci.butiki.payments.reconciliation;

import ci.butiki.payments.jeko.OperationStatus;
import ci.butiki.payments.jeko.StatementLine;
import ci.butiki.payments.jeko.StatementLine.Movement;
import ci.butiki.payments.reconciliation.StatementGap.Kind;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Compare le relevé d'un magasin aux mouvements que Butiki y connaît. Ne fait que constater. */
final class StatementComparison {

    /**
     * Mouvement attendu : essai de paiement, de reversement ou de remboursement.
     *
     * @param transactionId transaction de Jèko notée ici, pour un encaissement
     * @param moved Butiki tient l'argent pour parti ou reçu
     */
    record Expected(
            Movement movement,
            String reference,
            String transactionId,
            boolean moved,
            long amount,
            String currency,
            Instant createdAt) {}

    private StatementComparison() {}

    /**
     * @param settledBefore plus récent, un mouvement peut encore être en route
     * @param completeSince le relevé contient tout mouvement créé depuis : son absence se conclut
     */
    static List<StatementGap> gaps(
            List<StatementLine> lines, List<Expected> expected, Instant settledBefore, Instant completeSince) {
        Map<String, Expected> byReference = new HashMap<>();
        Map<String, Expected> byTransaction = new HashMap<>();
        for (Expected e : expected) {
            byReference.put(e.movement() + e.reference(), e);
            if (e.transactionId() != null) {
                byTransaction.put(e.transactionId(), e);
            }
        }
        List<StatementGap> gaps = new ArrayList<>();
        Map<Expected, StatementLine> succeeded = new HashMap<>();
        Map<Expected, StatementLine> seen = new HashMap<>();
        for (StatementLine line : lines.stream()
                .sorted(Comparator.comparing(StatementLine::createdAt))
                .toList()) {
            Expected match = line.type() == Movement.PAYMENT ? byTransaction.get(line.id()) : null;
            if (match == null && line.reference() != null) {
                match = byReference.get(line.type() + line.reference());
            }
            if (match != null) {
                seen.put(match, line);
            }
            if (line.status() != OperationStatus.SUCCESS) {
                continue;
            }
            boolean settled = line.createdAt().isBefore(settledBefore);
            if (match == null) {
                if (settled) {
                    gaps.add(gap(Kind.UNKNOWN_HERE, line.id(), null, line));
                }
            } else if (succeeded.putIfAbsent(match, line) != null) {
                gaps.add(gap(Kind.DUPLICATE, line.id(), match, line));
            } else if (!match.moved()) {
                if (settled) {
                    gaps.add(gap(Kind.NOT_SUCCEEDED_HERE, match.reference(), match, line));
                }
            } else if (line.amount().amount() != match.amount()
                    || !line.amount().currency().equals(match.currency())) {
                gaps.add(gap(Kind.AMOUNT, match.reference(), match, line));
            }
        }
        for (Expected e : expected) {
            if (!e.moved() || succeeded.containsKey(e) || !e.createdAt().isBefore(settledBefore)) {
                continue;
            }
            StatementLine line = seen.get(e);
            if (line != null) {
                gaps.add(gap(Kind.NOT_SUCCEEDED_AT_PROVIDER, e.reference(), e, line));
            } else if (!e.createdAt().isBefore(completeSince)) {
                gaps.add(gap(Kind.MISSING_AT_PROVIDER, e.reference(), e, null));
            }
        }
        return gaps;
    }

    private static StatementGap gap(Kind kind, String key, Expected expected, StatementLine line) {
        Instant at = line == null ? expected.createdAt() : line.createdAt();
        if (expected != null && expected.createdAt().isBefore(at)) {
            at = expected.createdAt();
        }
        return new StatementGap(
                kind,
                key,
                line == null ? expected.movement() : line.type(),
                expected == null ? line.reference() : expected.reference(),
                line == null ? expected.transactionId() : line.id(),
                expected == null ? null : expected.amount(),
                line == null ? null : line.amount().amount(),
                expected == null ? line.amount().currency() : expected.currency(),
                at);
    }
}
