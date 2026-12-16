package ci.butiki.payments.refund;

import ci.butiki.payments.account.MerchantKeys;
import ci.butiki.payments.jeko.JekoException;
import ci.butiki.payments.jeko.JekoMerchant;
import ci.butiki.payments.jeko.Money;
import ci.butiki.payments.jeko.NewContact;
import ci.butiki.payments.jeko.NewTransfer;
import ci.butiki.payments.jeko.OperationStatus;
import ci.butiki.payments.jeko.PaymentMethod;
import ci.butiki.payments.jeko.Transaction;
import ci.butiki.payments.jeko.Transfer;
import ci.butiki.payments.jeko.TransferAlreadyExistsException;
import ci.butiki.payments.secrets.SecretCipher;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Remboursement du payeur depuis le magasin Jèko de la boutique.
 *
 * <p>L'argent ne part que vers le numéro du payeur, pour le prix payé au plus, et une seule fois par paiement (clé
 * unique en base). Comme pour un reversement, un essai est enregistré avant d'être envoyé et reste ouvert tant que
 * Jèko n'a pas confirmé son échec : sans réponse, la <strong>même</strong> demande est renvoyée, avec la même
 * référence.
 */
@Service
class Refunds {

    private static final Logger LOG = LoggerFactory.getLogger(Refunds.class);
    /** Réponse 4xx qui ne dit pas que la demande a été refusée. */
    private static final int REQUEST_TIMEOUT = 408;

    private static final String INSUFFICIENT_BALANCE = "insufficient_balance";
    private static final String PAYER_NUMBER_COLUMN = "payer_number_enc";

    private final RefundStore store;
    private final JekoMerchant jeko;
    private final MerchantKeys merchants;
    private final SecretCipher cipher;
    private final RefundProperties settings;
    private final Clock clock;

    Refunds(
            RefundStore store,
            JekoMerchant jeko,
            MerchantKeys merchants,
            SecretCipher cipher,
            RefundProperties settings,
            Clock clock) {
        this.store = store;
        this.jeko = jeko;
        this.merchants = merchants;
        this.cipher = cipher;
        this.settings = settings;
        this.clock = clock;
    }

    /** Traite tout de suite un remboursement, s'il n'est pas déjà pris. */
    void process(UUID shopId, UUID refundId) {
        store.claim(shopId, refundId, settings.lease()).ifPresent(refund -> {
            advance(refund);
            store.release(refund);
        });
    }

    /** Traite le prochain remboursement dont l'heure est venue ; faux s'il n'y en a pas. */
    boolean processDue() {
        Optional<Refund> due = store.claimDue(settings.lease());
        due.ifPresent(refund -> {
            try {
                advance(refund);
                store.release(refund);
            } catch (RuntimeException e) {
                // La ligne reste réservée : elle reviendra à la fin de la réservation, pas tout de suite.
                LOG.error("Remboursement {} non traité", refund.id, e);
            }
        });
        return due.isPresent();
    }

    /**
     * Relit sans attendre un transfert qu'un webhook annonce terminé. Un webhook ne fait jamais envoyer d'argent.
     *
     * @return faux s'il faudra recommencer : remboursement occupé ou résultat pas encore lisible
     */
    boolean notified(UUID shopId, String reference, String transferId) {
        Optional<UUID> id = store.findNotified(shopId, reference, transferId);
        if (id.isEmpty()) {
            return true;
        }
        Optional<Refund> claimed = store.claim(shopId, id.get(), settings.lease());
        if (claimed.isEmpty()) {
            return false;
        }
        Refund refund = claimed.get();
        boolean settled = true;
        if (refund.reference != null && refund.maybeSent && refund.status != RefundStatus.COMPLETED) {
            var merchant = merchants.find(shopId);
            Reading reading = merchant.isEmpty() ? Reading.NONE : read(merchant.get(), refund);
            settled = reading.status != null && reading.status != OperationStatus.PENDING;
            if (settled) {
                apply(refund, reading);
                store.save(refund);
            }
        }
        store.release(refund);
        return settled;
    }

    List<Refund> list(UUID shopId) {
        return store.list(shopId);
    }

    /**
     * Relance d'un remboursement bloqué, une fois la cause corrigée.
     *
     * @return vide si la boutique n'a pas ce remboursement
     * @throws NotRetryableException s'il n'est pas bloqué, ou si seule l'équipe peut le débloquer
     */
    Optional<Refund> retry(UUID shopId, UUID refundId) {
        if (store.find(shopId, refundId).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(store.retry(shopId, refundId).orElseThrow(NotRetryableException::new));
    }

    static class NotRetryableException extends RuntimeException {}

    private void advance(Refund refund) {
        var merchant = merchants.find(refund.shopId).orElse(null);
        if (refund.mode != RefundMode.TRANSFER_FROM_STORE
                || refund.status == RefundStatus.COMPLETED
                || refund.status == RefundStatus.BLOCKED) {
            refund.nextAttemptAt = null;
            store.save(refund);
        } else if (refund.status == RefundStatus.SUBMITTED) {
            follow(refund, merchant);
        } else if (refund.reference == null) {
            start(refund, merchant);
        } else if (merchant != null && merchant.ready()) {
            send(refund, merchant);
        } else if (!refund.maybeSent) {
            // Jamais parti et ne peut plus partir tel quel : on l'écarte et on repart de la situation actuelle.
            refund.reference = null;
            start(refund, merchant);
        } else {
            // Peut-être parti, mais plus question de le renvoyer : seulement le chercher.
            follow(refund, merchant);
        }
    }

    /** Aucun essai en cours : en ouvrir un, sauf empêchement. */
    private void start(Refund refund, MerchantKeys.Merchant merchant) {
        if (merchant == null || !merchant.ready()) {
            block(refund, RefundBlockedReason.ACCOUNT_NOT_READY);
            store.save(refund);
            return;
        }
        Optional<String> payer = payerNumber(refund);
        if (payer.isEmpty()) {
            block(refund, RefundBlockedReason.PAYER_NUMBER_UNAVAILABLE);
            store.save(refund);
            return;
        }
        if (refund.contactId == null && !createContact(refund, merchant, payer.get())) {
            store.save(refund);
            return;
        }
        refund.attemptCount++;
        refund.checkCount = 0;
        refund.reference = "R" + refund.id.toString().replace("-", "") + "-" + refund.attemptCount;
        refund.attemptStartedAt = clock.instant();
        refund.maybeSent = false;
        refund.providerTransferId = null;
        send(refund, merchant);
    }

    /** Faux si le contact n'a pas pu être créé : le remboursement attend ou est bloqué. */
    private boolean createContact(Refund refund, MerchantKeys.Merchant merchant, String number) {
        try {
            refund.contactId = jeko.createContact(
                            merchant.key(), new NewContact("Client " + refund.orderNumber, PaymentMethod.WAVE, number))
                    .id();
            // Gardé tout de suite : une panne plus loin ne refait pas le contact.
            store.save(refund);
            return true;
        } catch (JekoException e) {
            LOG.warn("Remboursement {} : contact non créé : {}", refund.id, e.getMessage());
            if (e.outcome() == JekoException.Outcome.NOT_SENT || e.outcome() == JekoException.Outcome.UNKNOWN) {
                refund.status = RefundStatus.PENDING;
                refund.checkCount++;
                refund.nextAttemptAt = clock.instant().plus(delay(refund.checkCount));
            } else {
                block(refund, RefundBlockedReason.TRANSFER_REFUSED);
            }
            return false;
        }
    }

    private Optional<String> payerNumber(Refund refund) {
        return store.payerNumber(refund.shopId, refund.paymentId)
                .map(secret -> cipher.decrypt(secret, refund.shopId, PAYER_NUMBER_COLUMN));
    }

    /** Envoie, ou renvoie à l'identique, l'essai ouvert. */
    private void send(Refund refund, MerchantKeys.Merchant merchant) {
        boolean resend = refund.maybeSent;
        // Écrit avant l'appel : après une panne, l'essai est connu et sera renvoyé avec la même référence.
        refund.maybeSent = true;
        refund.status = RefundStatus.SUBMITTING;
        refund.nextAttemptAt = clock.instant();
        store.save(refund);

        Transfer transfer;
        try {
            transfer = jeko.createTransfer(
                    merchant.key(),
                    new NewTransfer(
                            refund.reference,
                            refund.contactId,
                            new Money(refund.amount, refund.currency),
                            "Remboursement commande " + refund.orderNumber));
        } catch (TransferAlreadyExistsException e) {
            follow(refund, merchant);
            return;
        } catch (JekoException e) {
            failedCall(refund, merchant, resend, e);
            return;
        }
        refund.providerTransferId = transfer.id();
        apply(
                refund,
                new Reading(
                        true,
                        transfer.status(),
                        transfer.fees() == null ? null : transfer.fees().amount()));
        store.save(refund);
    }

    private void failedCall(Refund refund, MerchantKeys.Merchant merchant, boolean resend, JekoException e) {
        LOG.warn("Remboursement {} : {}", refund.id, e.getMessage());
        if (e.outcome() == JekoException.Outcome.NOT_SENT) {
            // Un renvoi qui ne part pas ne dit rien du premier envoi.
            refund.maybeSent = resend;
            unresolved(refund, resend ? RefundStatus.UNKNOWN : RefundStatus.PENDING);
        } else if (e.outcome() == JekoException.Outcome.UNKNOWN || e.status() == REQUEST_TIMEOUT) {
            unresolved(refund, RefundStatus.UNKNOWN);
        } else if (!resend) {
            refused(refund, e.errorId());
        } else {
            // Le refus d'un renvoi peut venir du premier transfert lui-même (solde déjà débité).
            Reading reading = read(merchant, refund);
            boolean old = clock.instant().isAfter(refund.attemptStartedAt.plus(settings.absentAfter()));
            if (reading.status != null) {
                apply(refund, reading);
            } else if (reading.complete && old && !INSUFFICIENT_BALANCE.equals(e.errorId())) {
                toReview(refund, e.errorId());
            } else {
                // Un solde insuffisant ne conclut jamais : le premier transfert l'a peut-être débité.
                unresolved(refund, RefundStatus.UNKNOWN);
            }
        }
        store.save(refund);
    }

    /** Lit le résultat d'un essai peut-être parti, sans rien envoyer. */
    private void follow(Refund refund, MerchantKeys.Merchant merchant) {
        if (merchant == null) {
            LOG.error("Remboursement {} illisible : la boutique {} n'a plus de clé", refund.id, refund.shopId);
            unresolved(refund, waiting(refund));
        } else {
            Reading reading = read(merchant, refund);
            if (reading.status == null) {
                unresolved(refund, waiting(refund));
            } else {
                apply(refund, reading);
            }
        }
        store.save(refund);
    }

    private static RefundStatus waiting(Refund refund) {
        return refund.status == RefundStatus.SUBMITTED ? RefundStatus.SUBMITTED : RefundStatus.UNKNOWN;
    }

    /**
     * @param complete Jèko a répondu : sans statut, le transfert n'existe pas dans sa liste
     * @param status {@code null} si le transfert n'a pas été trouvé ou lu
     */
    private record Reading(boolean complete, OperationStatus status, Long fees) {
        static final Reading NONE = new Reading(false, null, null);
    }

    private Reading read(MerchantKeys.Merchant merchant, Refund refund) {
        try {
            if (refund.providerTransferId != null) {
                Transfer transfer = jeko.transfer(merchant.key(), refund.providerTransferId);
                return matching(
                        refund,
                        refund.reference.equals(transfer.reference()),
                        transfer.amount(),
                        transfer.status(),
                        transfer.fees());
            }
            Optional<Transaction> found = jeko.findTransfer(
                    merchant.key(), refund.reference, LocalDate.ofInstant(refund.attemptStartedAt, ZoneOffset.UTC));
            if (found.isEmpty()) {
                return new Reading(true, null, null);
            }
            Transaction transaction = found.get();
            return matching(refund, true, transaction.amount(), transaction.status(), transaction.fees());
        } catch (JekoException e) {
            LOG.warn("Remboursement {} à relire : {}", refund.id, e.getMessage());
            return Reading.NONE;
        }
    }

    private Reading matching(Refund refund, boolean sameReference, Money amount, OperationStatus status, Money fees) {
        if (!sameReference
                || amount.amount() != refund.amount
                || !amount.currency().equals(refund.currency)) {
            LOG.error("Le transfert lu pour le remboursement {} ne correspond pas à l'ordre donné", refund.id);
            return Reading.NONE;
        }
        return new Reading(true, status, fees == null ? null : fees.amount());
    }

    private void apply(Refund refund, Reading reading) {
        refund.blockedReason = null;
        switch (reading.status) {
            case SUCCESS -> {
                refund.status = RefundStatus.COMPLETED;
                refund.providerFeeAmount = reading.fees;
                refund.completedAt = clock.instant();
                refund.nextAttemptAt = null;
            }
            case PENDING -> unresolved(refund, RefundStatus.SUBMITTED);
            // Échec confirmé : seul cas, avec le refus, où un nouvel essai est permis.
            case ERROR -> {
                refund.reference = null;
                refund.maybeSent = false;
                refund.providerTransferId = null;
                refund.failureCount++;
                List<Duration> delays = settings.retryDelays();
                if (refund.failureCount > delays.size()) {
                    block(refund, RefundBlockedReason.FAILED_TOO_OFTEN);
                } else {
                    refund.status = RefundStatus.PENDING;
                    refund.nextAttemptAt = clock.instant().plus(delays.get(refund.failureCount - 1));
                }
            }
        }
    }

    private void refused(Refund refund, String errorId) {
        refund.reference = null;
        refund.maybeSent = false;
        block(
                refund,
                switch (errorId == null ? "" : errorId) {
                    case INSUFFICIENT_BALANCE -> RefundBlockedReason.INSUFFICIENT_BALANCE;
                    default -> RefundBlockedReason.TRANSFER_REFUSED;
                });
    }

    /**
     * Introuvable chez Jèko mais refusé au renvoi : rien ne prouve que le premier envoi a échoué. L'essai reste ouvert,
     * aucun autre ne peut partir, et seule l'équipe peut débloquer. Un webhook peut encore apporter le résultat.
     */
    private static void toReview(Refund refund, String errorId) {
        block(refund, RefundBlockedReason.REVIEW_REQUIRED);
        LOG.error(
                "Remboursement {} à vérifier par l'équipe (référence {}, refus {})",
                refund.id,
                refund.reference,
                errorId);
    }

    private static void block(Refund refund, RefundBlockedReason reason) {
        refund.status = RefundStatus.BLOCKED;
        refund.blockedReason = reason;
        refund.nextAttemptAt = null;
        LOG.error("Remboursement {} bloqué : {}", refund.id, reason);
    }

    /** Pas de résultat : revenir plus tard, sans jamais abandonner un essai peut-être parti. */
    private void unresolved(Refund refund, RefundStatus status) {
        refund.status = status;
        refund.checkCount++;
        Instant now = clock.instant();
        refund.nextAttemptAt = now.plus(delay(refund.checkCount));
        if (refund.attemptStartedAt != null && now.isAfter(refund.attemptStartedAt.plus(settings.alertAfter()))) {
            LOG.error(
                    "Remboursement {} toujours sans résultat ({}, référence {})", refund.id, status, refund.reference);
        }
    }

    private Duration delay(int checks) {
        List<Duration> delays = settings.checkDelays();
        return delays.get(Math.min(checks, delays.size()) - 1);
    }
}
