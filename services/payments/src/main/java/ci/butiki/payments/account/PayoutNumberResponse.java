package ci.butiki.payments.account;

import java.time.Instant;

/**
 * Changement de numéro en cours, sans numéro en clair.
 *
 * @param pendingNumberMasked nouveau numéro demandé, ou {@code null}
 * @param effectiveAt fin de la retenue ; {@code null} tant que le code n'est pas saisi
 * @param nextChangeAt date à partir de laquelle un autre changement sera possible, ou {@code null}
 */
record PayoutNumberResponse(String pendingNumberMasked, Instant effectiveAt, Instant nextChangeAt) {}
