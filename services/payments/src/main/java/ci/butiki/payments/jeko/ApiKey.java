package ci.butiki.payments.jeko;

/** Clé plateforme qui vient d'être créée pour un marchand. */
public record ApiKey(String businessId, ApiCredentials credentials) {}
