package ci.butiki.payments.payment;

import ci.butiki.payments.secrets.EncryptedSecret;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;

/** Ligne de {@code payments.payments} : un essai de paiement d'une commande. */
class Payment {

    final UUID shopId;
    final UUID id;
    /** Numéro de prise en charge : une écriture faite avec un numéro dépassé est refusée. */
    final long version;

    Purpose purpose = Purpose.ORDER;
    /** Pays du compte Jèko de Butiki qui encaisse ; seulement pour un abonnement. */
    String platformCountry;
    /** Commande, ou échéance d'abonnement. */
    UUID orderId;

    String orderNumber;
    int attempt;
    String currency;
    long merchantAmount;
    long feeAmount;
    long grossAmount;
    int collectionRateBps;
    int payoutRateBps;
    String shopHost;
    String reference;
    String providerRequestId;
    URI redirectUrl;
    PaymentStatus status;
    Instant deadlineAt;
    Instant expiresAt;
    Instant requestedAt;
    Instant nextCheckAt;
    Instant lastCheckedAt;
    int checkCount;
    String providerTransactionId;
    Long paidAmount;
    Long providerFeeAmount;
    EncryptedSecret payerNumber;
    String payerNumberHash;
    String payerNumberMasked;
    boolean late;
    String failureReason;

    Payment(UUID shopId, UUID id, long version) {
        this.shopId = shopId;
        this.id = id;
        this.version = version;
    }

    /** Premier essai d'une commande, ou suivant : mêmes montants, repère neuf. */
    static Payment attempt(UUID shopId, UUID orderId, int attempt) {
        var payment = new Payment(shopId, UUID.randomUUID(), 0);
        payment.orderId = orderId;
        payment.attempt = attempt;
        payment.reference = "P" + payment.id.toString().replace("-", "");
        payment.status = PaymentStatus.CREATED;
        return payment;
    }

    Payment next() {
        Payment next = attempt(shopId, orderId, attempt + 1);
        next.purpose = purpose;
        next.platformCountry = platformCountry;
        next.orderNumber = orderNumber;
        next.currency = currency;
        next.merchantAmount = merchantAmount;
        next.feeAmount = feeAmount;
        next.grossAmount = grossAmount;
        next.collectionRateBps = collectionRateBps;
        next.payoutRateBps = payoutRateBps;
        next.shopHost = shopHost;
        next.deadlineAt = deadlineAt;
        next.expiresAt = expiresAt;
        return next;
    }

    @Override
    public String toString() {
        return "Payment[shopId=" + shopId + ", id=" + id + ", status=" + status + "]";
    }
}
