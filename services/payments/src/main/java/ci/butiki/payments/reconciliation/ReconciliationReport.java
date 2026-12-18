package ci.butiki.payments.reconciliation;

import java.time.Instant;

/**
 * Résultat d'un rapprochement.
 *
 * @param feesOver paiements dont les frais prélevés par Jèko dépassent les frais attendus de plus que la tolérance : le
 *     commerçant reçoit moins que prévu
 * @param feeGap somme (signée, unités mineures) des frais prélevés moins les frais attendus, tous paiements lus
 * @param feesUnknown paiements réussis sans frais prélevés connus
 * @param orphanPayments paiements réussis ni reversés ni remboursés après le délai de grâce : Commerce ne les a pas
 *     appliqués
 * @param amountMismatches paiements reçus pour un autre montant que celui demandé
 * @param payoutsBlocked reversements bloqués
 * @param payoutsStuck reversements envoyés ou incertains depuis trop longtemps
 * @param refundsBlocked remboursements bloqués
 * @param refundsStuck remboursements envoyés ou incertains depuis trop longtemps
 * @param platformUnswept encaissements d'abonnement réussis et non virés vers Butiki après le délai de grâce
 * @param platformPayoutsBlocked virements quotidiens vers Butiki bloqués
 * @param platformPayoutsStuck virements quotidiens envoyés ou incertains depuis trop longtemps
 * @param platformPayoutsLate virements quotidiens pas encore payés bien après leur création (retenus, contact
 *     indisponible, essais qui n'aboutissent pas)
 */
record ReconciliationReport(
        Instant at,
        long feesOver,
        long feeGap,
        long feesUnknown,
        long orphanPayments,
        long amountMismatches,
        long payoutsBlocked,
        long payoutsStuck,
        long refundsBlocked,
        long refundsStuck,
        long platformUnswept,
        long platformPayoutsBlocked,
        long platformPayoutsStuck,
        long platformPayoutsLate) {

    static ReconciliationReport none() {
        return new ReconciliationReport(Instant.EPOCH, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    /** Quelque chose demande l'attention de l'équipe. */
    boolean anomalies() {
        return feesOver > 0
                || orphanPayments > 0
                || amountMismatches > 0
                || payoutsBlocked > 0
                || payoutsStuck > 0
                || refundsBlocked > 0
                || refundsStuck > 0
                || platformUnswept > 0
                || platformPayoutsBlocked > 0
                || platformPayoutsStuck > 0
                || platformPayoutsLate > 0;
    }
}
