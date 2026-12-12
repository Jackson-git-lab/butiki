package ci.butiki.payments.jeko;

/** Montant en unités mineures de la devise ; la conversion vers les centièmes de Jèko reste dans l'adaptateur. */
public record Money(long amount, String currency) {}
