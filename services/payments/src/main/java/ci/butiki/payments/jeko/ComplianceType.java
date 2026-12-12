package ci.butiki.payments.jeko;

/** Vérification d'identité (KYC), puis d'entreprise (KYB, seulement après un KYC réussi). */
public enum ComplianceType {
    KYC,
    KYB
}
