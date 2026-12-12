package ci.butiki.payments.jeko;

/** Clé plateforme d'un marchand et son magasin dédié. */
public record MerchantKey(ApiCredentials credentials, String storeId) {}
