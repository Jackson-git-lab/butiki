package ci.butiki.payments.account;

import java.util.UUID;

/** Ce que Paiements demande à Commerce sur une boutique. */
interface ShopLookup {

    /** @param accessToken jeton de l'utilisateur : Commerce vérifie lui-même son accès */
    Shop find(UUID shopId, String accessToken);

    /** @param country code ISO du pays, fixé à la création de la boutique */
    record Shop(String country) {}

    class UnavailableException extends RuntimeException {
        UnavailableException(Throwable cause) {
            super("Commerce ne répond pas", cause);
        }
    }
}
