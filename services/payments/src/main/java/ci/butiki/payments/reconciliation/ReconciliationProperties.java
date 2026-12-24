package ci.butiki.payments.reconciliation;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Rapprochement ({@code butiki.payments.reconciliation.*}).
 *
 * @param interval délai entre deux rapprochements, le premier une minute après le démarrage
 * @param window période relue pour les frais et les montants divergents
 * @param grace délai laissé à Commerce et aux reversements avant de tenir un paiement pour orphelin
 * @param stuckAfter âge à partir duquel un reversement ou un remboursement sans résultat est tenu pour coincé
 * @param platformGrace délai au-delà duquel un encaissement d'abonnement non viré vers Butiki est tenu pour oublié
 * @param feeTolerance écart toléré, en unités mineures, entre les frais prélevés et les frais attendus (arrondis)
 * @param deadLetterCheck délai entre deux lectures des files mortes
 * @param statementWindow mouvements de Butiki cherchés dans les relevés de Jèko
 * @param statementGrace âge avant de tenir un mouvement pour définitif
 * @param statementPause attente entre deux magasins lus, pour laisser aux paiements la limite d'appels de Jèko
 */
@ConfigurationProperties("butiki.payments.reconciliation")
record ReconciliationProperties(
        @DefaultValue("24h") Duration interval,
        @DefaultValue("7d") Duration window,
        @DefaultValue("1h") Duration grace,
        @DefaultValue("1h") Duration stuckAfter,
        @DefaultValue("48h") Duration platformGrace,
        @DefaultValue("1") long feeTolerance,
        @DefaultValue("5m") Duration deadLetterCheck,
        @DefaultValue("7d") Duration statementWindow,
        @DefaultValue("2h") Duration statementGrace,
        @DefaultValue("500ms") Duration statementPause) {}
