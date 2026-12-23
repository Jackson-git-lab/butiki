package ci.butiki.payments.refund;

/** Comment le payeur est remboursé. */
public enum RefundMode {
    /** Transfert du magasin Jèko de la boutique vers le numéro du payeur, tant que le reversement n'est pas parti. */
    TRANSFER_FROM_STORE,
    /** Le commerçant a déjà rendu l'argent lui-même, par Wave, et le déclare. */
    DECLARED_BY_MERCHANT
}
