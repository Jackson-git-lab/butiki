package ci.butiki.payments.payment;

import ci.butiki.payments.account.PlatformAccounts;
import ci.butiki.payments.jeko.JekoException;
import ci.butiki.payments.jeko.JekoMerchant;
import ci.butiki.payments.jeko.Money;
import ci.butiki.payments.jeko.NewPaymentRequest;
import ci.butiki.payments.jeko.PaymentMethod;
import ci.butiki.payments.jeko.PaymentRequest;
import ci.butiki.payments.jeko.Transaction;
import ci.butiki.payments.secrets.NumberFingerprint;
import ci.butiki.payments.secrets.SecretCipher;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Demande de paiement d'une commande, de sa création chez Jèko à son résultat. La lecture du statut chez Jèko fait foi.
 *
 * <p>Une demande restée sans réponse (délai dépassé, réponse illisible) est renvoyée avec la <strong>même</strong>
 * référence : Jèko ne peut pas la créer deux fois. S'il répond qu'elle existe déjà, son lien de paiement n'a jamais été
 * donné au client : l'essai est abandonné et un nouveau peut suivre.
 */
@Service
class Payments {

    private static final Logger LOG = LoggerFactory.getLogger(Payments.class);
    private static final Duration NOT_SENT_DELAY = Duration.ofMinutes(1);
    private static final int MAX_REASON = 100;

    private final PaymentStore store;
    private final CancelledOrders cancelled;
    private final JekoMerchant jeko;
    private final PaymentKeys keys;
    private final PaymentTokens tokens;
    private final SecretCipher cipher;
    private final NumberFingerprint fingerprint;
    private final PaymentProperties.Request settings;
    private final SubscriptionProperties subscription;
    private final Clock clock;

    Payments(
            PaymentStore store,
            CancelledOrders cancelled,
            JekoMerchant jeko,
            PaymentKeys keys,
            PaymentTokens tokens,
            SecretCipher cipher,
            NumberFingerprint fingerprint,
            PaymentProperties properties,
            SubscriptionProperties subscription,
            Clock clock) {
        this.store = store;
        this.cancelled = cancelled;
        this.jeko = jeko;
        this.keys = keys;
        this.tokens = tokens;
        this.cipher = cipher;
        this.fingerprint = fingerprint;
        this.settings = properties.request();
        this.subscription = subscription;
        this.clock = clock;
    }

    /** Traite tout de suite un essai, s'il n'est pas déjà pris. */
    void process(UUID shopId, UUID paymentId) {
        store.claim(shopId, paymentId, settings.lease()).ifPresent(this::advance);
    }

    /** Traite le prochain essai dont l'heure est venue ; faux s'il n'y en a pas. */
    boolean processDue() {
        Optional<Payment> due = store.claimDue(settings.lease());
        due.ifPresent(payment -> {
            try {
                advance(payment);
            } catch (RuntimeException e) {
                // La ligne reste réservée : elle reviendra à la fin de la réservation, pas tout de suite.
                LOG.error("Paiement {} non traité", payment.id, e);
            }
        });
        return due.isPresent();
    }

    /**
     * Relit sans attendre un paiement qu'un webhook annonce terminé. Sans résultat, le calendrier des lectures
     * planifiées ne change pas.
     *
     * @return faux s'il faudra recommencer : paiement occupé ou résultat pas encore lisible
     */
    boolean notified(UUID shopId, String reference, String providerRequestId) {
        var found = PlatformAccounts.INBOX_SHOP.equals(shopId)
                ? store.findNotifiedPlatform(reference, providerRequestId)
                : store.findNotified(shopId, reference, providerRequestId);
        var known = found.filter(payment -> payment.status.awaitsResult());
        if (known.isEmpty()) {
            return true;
        }
        var claimed = store.claim(known.get().shopId, known.get().id, settings.lease());
        if (claimed.isEmpty()) {
            return false;
        }
        Payment payment = claimed.get();
        // Le résultat a pu arriver entre les deux lectures.
        boolean settled = !payment.status.awaitsResult() || check(payment, true);
        store.release(payment);
        return settled;
    }

    boolean genuine(String token) {
        return tokens.orderId(token).isPresent();
    }

    /** Dernier essai de la commande du lien, relu chez Jèko s'il est ouvert et n'a pas été lu récemment. */
    Optional<Payment> find(String token) {
        Optional<UUID> orderId = tokens.orderId(token);
        Optional<Payment> latest = orderId.flatMap(store::latestOfOrder);
        if (latest.isEmpty()) {
            return latest;
        }
        Payment payment = latest.get();
        Optional<Payment> stale = store.claimStale(payment.shopId, payment.id, settings.lease(), settings.staleAfter());
        if (stale.isEmpty()) {
            return latest;
        }
        advance(stale.get());
        return store.latestOfOrder(payment.orderId);
    }

    /** Le délai de paiement court encore et la commande n'est pas annulée. */
    boolean open(Payment payment) {
        return clock.instant().isBefore(payment.deadlineAt) && !cancelled.contains(payment.shopId, payment.orderId);
    }

    boolean retryable(Payment payment) {
        return payment.status.allowsNewAttempt()
                && payment.attempt < settings.maxAttempts()
                && open(payment)
                && keys.forRequest(payment).isPresent();
    }

    /**
     * Nouvel essai après un échec. Un essai déjà ouvert est rendu tel quel.
     *
     * @return vide si le lien est inconnu
     * @throws NotRetryableException si la commande ne peut plus être payée
     */
    Optional<Payment> retry(String token) {
        Optional<Payment> latest = tokens.orderId(token).flatMap(store::latestOfOrder);
        if (latest.isEmpty() || latest.get().status.active()) {
            return latest;
        }
        if (!retryable(latest.get())) {
            throw new NotRetryableException();
        }
        Payment next = latest.get().next();
        if (store.insert(next)) {
            process(next.shopId, next.id);
        }
        return store.latestOfOrder(next.orderId);
    }

    static class NotRetryableException extends RuntimeException {}

    private void advance(Payment payment) {
        switch (payment.status) {
            case CREATED -> request(payment);
            case REQUESTED, EXPIRED -> check(payment, false);
            default -> {
                payment.nextCheckAt = null;
                store.save(payment);
            }
        }
        store.release(payment);
    }

    private void request(Payment payment) {
        if (!open(payment)) {
            refuse(payment, "closed");
            return;
        }
        var key = keys.forRequest(payment);
        if (key.isEmpty()) {
            refuse(payment, "account-not-ready");
            return;
        }
        String template = payment.purpose == Purpose.SUBSCRIPTION ? subscription.returnUrl() : settings.returnUrl();
        URI back = URI.create(
                template.replace("{host}", payment.shopHost).replace("{token}", tokens.issue(payment.orderId)));
        PaymentRequest created;
        try {
            created = jeko.createPaymentRequest(
                    key.get(),
                    new NewPaymentRequest(
                            payment.reference,
                            new Money(payment.grossAmount, payment.currency),
                            PaymentMethod.WAVE,
                            back,
                            back));
        } catch (JekoException e) {
            if (e.outcome() == JekoException.Outcome.REJECTED) {
                refuse(payment, e.errorId());
                return;
            }
            LOG.warn("Demande du paiement {} à renvoyer : {}", payment.id, e.getMessage());
            payment.checkCount++;
            Duration delay = payment.checkCount == 1 ? settings.retryDelay() : settings.checkInterval();
            payment.nextCheckAt = earliest(clock.instant().plus(delay), payment.deadlineAt);
            store.save(payment);
            return;
        }
        Instant now = clock.instant();
        payment.status = PaymentStatus.REQUESTED;
        payment.providerRequestId = created.id();
        payment.redirectUrl = created.redirectUrl();
        payment.requestedAt = now;
        payment.lastCheckedAt = now;
        payment.checkCount = 0;
        payment.nextCheckAt = earliest(now.plus(settings.checkInterval()), payment.deadlineAt);
        store.save(payment);
    }

    private void refuse(Payment payment, String reason) {
        payment.status = PaymentStatus.REQUEST_FAILED;
        payment.failureReason = reason;
        payment.nextCheckAt = null;
        store.save(payment);
    }

    /**
     * @param notified lecture provoquée par un webhook : elle ne compte pas si elle ne donne rien
     * @return vrai si le résultat est connu
     */
    private boolean check(Payment payment, boolean notified) {
        var key = keys.forCheck(payment);
        if (key.isEmpty()) {
            LOG.error("Paiement {} illisible : plus de clé pour {}", payment.id, payment.purpose);
            if (!notified) {
                stillPending(payment);
            }
            return false;
        }
        PaymentRequest found;
        try {
            found = jeko.paymentRequest(key.get(), payment.providerRequestId);
        } catch (JekoException e) {
            LOG.warn("Paiement {} à relire : {}", payment.id, e.getMessage());
            if (notified) {
                return false;
            }
            // Rien n'est parti (limite, circuit ouvert) : cette lecture ne compte pas avant l'abandon.
            if (e.outcome() == JekoException.Outcome.NOT_SENT && payment.status == PaymentStatus.EXPIRED) {
                payment.nextCheckAt = clock.instant().plus(NOT_SENT_DELAY);
                store.save(payment);
            } else {
                stillPending(payment);
            }
            return false;
        }
        payment.lastCheckedAt = clock.instant();
        switch (found.status()) {
            case SUCCESS -> {
                if (found.transaction() == null) {
                    // Sans le montant encaissé, rien ne peut être confirmé.
                    LOG.error("Paiement {} annoncé réussi sans transaction", payment.id);
                    unresolved(payment, notified);
                    return false;
                }
                paid(payment, found.transaction());
            }
            case ERROR -> {
                payment.status = PaymentStatus.FAILED;
                payment.failureReason = reason(found.errorReason());
                payment.nextCheckAt = null;
                store.save(payment);
            }
            case PENDING -> {
                unresolved(payment, notified);
                return false;
            }
        }
        return true;
    }

    /** Lu chez Jèko sans résultat : seule une lecture planifiée avance le calendrier. */
    private void unresolved(Payment payment, boolean notified) {
        if (notified) {
            store.save(payment);
        } else {
            stillPending(payment);
        }
    }

    private void paid(Payment payment, Transaction transaction) {
        payment.providerTransactionId = transaction.id();
        payment.paidAmount = transaction.amount().amount();
        payment.providerFeeAmount =
                transaction.fees() == null ? null : transaction.fees().amount();
        payment.nextCheckAt = null;
        String payer = transaction.counterpartNumber();
        if (payer != null && !payer.isBlank()) {
            payment.payerNumber = cipher.encrypt(payer, payment.shopId, "payer_number_enc");
            payment.payerNumberHash = fingerprint.of(payer);
            payment.payerNumberMasked = NumberFingerprint.mask(payer);
        }
        if (payment.paidAmount != payment.grossAmount
                || !transaction.amount().currency().equals(payment.currency)) {
            LOG.error(
                    "Montant divergent pour le paiement {} : {} {} reçus, {} {} attendus",
                    payment.id,
                    payment.paidAmount,
                    transaction.amount().currency(),
                    payment.grossAmount,
                    payment.currency);
            payment.status = PaymentStatus.AMOUNT_MISMATCH;
        } else {
            payment.late =
                    payment.status == PaymentStatus.EXPIRED || clock.instant().isAfter(payment.expiresAt);
            payment.status = PaymentStatus.SUCCEEDED;
        }
        store.save(payment);
    }

    /** Pas de résultat : relire plus tard, expirer à l'échéance, puis abandonner. */
    private void stillPending(Payment payment) {
        Instant now = clock.instant();
        List<Duration> late = settings.lateChecks();
        if (payment.status == PaymentStatus.EXPIRED) {
            payment.checkCount++;
            if (payment.checkCount < late.size()) {
                payment.nextCheckAt = now.plus(late.get(payment.checkCount));
            } else {
                payment.status = PaymentStatus.ABANDONED;
                payment.nextCheckAt = null;
            }
        } else if (!now.isBefore(payment.deadlineAt)) {
            payment.status = PaymentStatus.EXPIRED;
            payment.checkCount = 0;
            payment.nextCheckAt = late.isEmpty() ? null : now.plus(late.getFirst());
        } else {
            Duration interval = now.isBefore(payment.requestedAt.plus(settings.fastFor()))
                    ? settings.checkInterval()
                    : settings.slowCheckInterval();
            payment.nextCheckAt = earliest(now.plus(interval), payment.deadlineAt);
        }
        store.save(payment);
    }

    private static Instant earliest(Instant first, Instant second) {
        return first.isBefore(second) ? first : second;
    }

    private static String reason(String reason) {
        return reason == null || reason.length() <= MAX_REASON ? reason : reason.substring(0, MAX_REASON);
    }
}
