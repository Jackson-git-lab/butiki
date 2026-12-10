package ci.butiki.commerce.catalog;

import java.util.UUID;

/** Publié dans la transaction qui crée, modifie ou archive un produit ; écouté après le commit. */
public record ProductChanged(UUID shopId, UUID productId) {}
