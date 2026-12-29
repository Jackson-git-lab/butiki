package ci.butiki.payments.account;

import ci.butiki.payments.jeko.ComplianceStatus;
import ci.butiki.payments.secrets.EncryptedSecret;
import java.time.Instant;
import java.util.UUID;

/** Ligne de {@code payments.merchant_accounts} : le compte de paiement d'une boutique. */
class MerchantAccount {

    final UUID shopId;
    final String country;
    /** Numéro de prise en charge : une écriture faite avec un numéro dépassé est refusée. */
    final long version;

    String businessName;
    AccountStatus status;
    String businessId;
    String storeId;
    EncryptedSecret apiKeyId;
    EncryptedSecret apiKey;
    EncryptedSecret webhookSecret;
    boolean feeCatalogAssigned;
    ComplianceStatus kycStatus;
    String complianceId;
    String payoutContactId;
    /** Reversements suspendus jusqu'à cette date après un changement de numéro. */
    Instant payoutsHoldUntil;
    /** Reversements retenus jusqu'à cette date pour risque, ou {@code null}. */
    Instant riskHoldUntil;

    EncryptedSecret payoutNumber;
    String payoutNumberHash;
    String payoutNumberMasked;
    Instant kycStartedAt;
    Instant lastCheckedAt;
    Instant nextCheckAt;

    MerchantAccount(UUID shopId, String country, long version) {
        this.shopId = shopId;
        this.country = country;
        this.version = version;
    }

    /** Une vérification est lancée et le compte n'est pas encore ouvert. */
    boolean awaitsVerification() {
        return complianceId != null
                && status != AccountStatus.READY
                && status != AccountStatus.SUSPENDED
                && status != AccountStatus.CLOSED;
    }

    @Override
    public String toString() {
        return "MerchantAccount[shopId=" + shopId + ", status=" + status + "]";
    }
}
