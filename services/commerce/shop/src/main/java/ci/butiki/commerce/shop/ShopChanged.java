package ci.butiki.commerce.shop;

import java.util.UUID;

/** Publié dans la transaction qui modifie une boutique (apparence, informations légales, publication). */
public record ShopChanged(UUID shopId) {}
