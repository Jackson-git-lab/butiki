package ci.butiki.commerce.orders;

/** Comment le commerçant rembourse le client. */
public enum RefundMode {
    /** Paiements rend le prix depuis le magasin de la boutique vers le numéro du payeur : possible avant le reversement. */
    TRANSFER_FROM_STORE,
    /** Le commerçant a déjà remboursé le client lui-même et le déclare. */
    DECLARED_BY_MERCHANT
}
