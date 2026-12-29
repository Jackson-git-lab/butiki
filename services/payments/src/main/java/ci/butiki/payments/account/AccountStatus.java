package ci.butiki.payments.account;

/** Avancement du compte de paiement d'une boutique. */
public enum AccountStatus {
    /** Aucune inscription commencée ; jamais enregistré en base. */
    NOT_STARTED(OnlinePaymentStatus.NONE),
    /** Formulaire reçu, entreprise pas encore créée chez Jèko. */
    DRAFT(OnlinePaymentStatus.NONE),
    /** Entreprise créée chez Jèko, réglages en cours. */
    ONBOARDED(OnlinePaymentStatus.PENDING),
    KYC_PENDING(OnlinePaymentStatus.PENDING),
    KYC_SUBMITTED(OnlinePaymentStatus.PENDING),
    KYC_FAILED(OnlinePaymentStatus.PENDING),
    READY(OnlinePaymentStatus.READY),
    SUSPENDED(OnlinePaymentStatus.SUSPENDED),
    /** Boutique fermée : argent soldé, clés et numéro effacés. */
    CLOSED(OnlinePaymentStatus.NONE);

    private final OnlinePaymentStatus published;

    AccountStatus(OnlinePaymentStatus published) {
        this.published = published;
    }

    /** Ce que les autres services ont besoin de savoir. */
    OnlinePaymentStatus published() {
        return published;
    }
}
