package ci.butiki.payments.review;

import java.util.UUID;

/** Qui décide. L'adresse n'est gardée que sous forme d'empreinte. */
public record Reviewer(UUID id, byte[] ipHash) {}
