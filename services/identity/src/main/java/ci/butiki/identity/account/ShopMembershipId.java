package ci.butiki.identity.account;

import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.UUID;

/** Clé d'une appartenance : la boutique en tête, comme dans toutes les clés multi-locataires. */
@Embeddable
public record ShopMembershipId(UUID shopId, UUID accountId) implements Serializable {}
