package ci.butiki.identity.consent;

import java.io.Serializable;
import java.util.UUID;

/** Clé d'un consentement : un compte, un canal. */
public record AccountConsentId(UUID accountId, ConsentChannel channel) implements Serializable {}
