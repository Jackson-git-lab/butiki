package ci.butiki.payments.payout;

import ci.butiki.payments.account.MerchantKeys;
import ci.butiki.payments.jeko.JekoException;
import ci.butiki.payments.jeko.JekoMerchant;
import ci.butiki.payments.jeko.Money;
import ci.butiki.payments.jeko.NewTransfer;
import ci.butiki.payments.jeko.OperationStatus;
import ci.butiki.payments.jeko.Transaction;
import ci.butiki.payments.jeko.Transfer;
import ci.butiki.payments.jeko.TransferAlreadyExistsException;
import ci.butiki.payments.payment.CancelledOrders;
import ci.butiki.payments.review.Observed;
import ci.butiki.payments.review.ReviewDecision;
import ci.butiki.payments.review.ReviewRejectedException;
import ci.butiki.payments.review.ReviewRequest;
import ci.butiki.payments.review.ReviewRules;
import ci.butiki.payments.review.Reviewer;
import ci.butiki.payments.review.TransferKind;
import ci.butiki.payments.review.TransferReview;
import ci.butiki.payments.review.TransferReviews;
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
 * Reversement du prix d'une commande payée en ligne sur le Wave du commerçant.
 *
 * <p>De l'argent part à chaque ordre. Un essai est donc enregistré avant d'être envoyé, et reste ouvert tant que Jèko
 * n'a pas confirmé son échec : sans réponse, la <strong>même</strong> demande est renvoyée avec la même référence.
 * L'argent ne part que vers le contact enregistré de la boutique.
 */
@Service
class Payouts {

    private static final Logger LOG = LoggerFactory.getLogger(Payouts.class);
    /** Réponse 4xx qui ne dit pas que la demande a été refusée. */
    private static final int REQUEST_TIMEOUT = 408;

    private static final String INSUFFICIENT_BALANCE = "insufficient_balance";

    private final PayoutStore store;
    private final CancelledOrders cancelled;
    private final JekoMerchant jeko;
    private final MerchantKeys merchants;
    private final TransferReviews reviews;
    private final ReviewRules rules;
    private final PayoutProperties settings;
    private final Clock clock;

    Payouts(
            PayoutStore store,
            CancelledOrders cancelled,
            JekoMerchant jeko,
            MerchantKeys merchants,
            TransferReviews reviews,
            ReviewRules rules,
            PayoutProperties settings,
            Clock clock) {
        this.store = store;
        this.cancelled = cancelled;
        this.jeko = jeko;
        this.merchants = merchants;
        this.reviews = reviews;
        this.rules = rules;
        this.settings = settings;
        this.clock = clock;
    }

    /** Traite tout de suite un reversement, s'il n'est pas déjà pris. */
    void process(UUID shopId, UUID payoutId) {
        store.claim(shopId, payoutId, settings.lease()).ifPresent(payout -> {
            advance(payout);
            store.release(payout);
        });
    }

    /** Traite le prochain reversement dont l'heure est venue ; faux s'il n'y en a pas. */
    boolean processDue() {
        Optional<Payout> due = store.claimDue(settings.lease());
        due.ifPresent(payout -> {
            try {
                advance(payout);
                store.release(payout);
            } catch (RuntimeException e) {
                // La ligne reste réservée : elle reviendra à la fin de la réservation, pas tout de suite.
                LOG.error("Reversement {} non traité", payout.id, e);
            }
        });
        return due.isPresent();
    }

    /**
     * Relit sans attendre un transfert qu'un webhook annonce terminé. Un webhook ne fait jamais envoyer d'argent.
     *
     * @return faux s'il faudra recommencer : reversement occupé ou résultat pas encore lisible
     */
    boolean notified(UUID shopId, String reference, String transferId) {
        Optional<UUID> id = store.findNotified(shopId, reference, transferId);
        if (id.isEmpty()) {
            return true;
        }
        Optional<Payout> claimed = store.claim(shopId, id.get(), settings.lease());
        if (claimed.isEmpty()) {
            return false;
        }
        Payout payout = claimed.get();
        boolean settled = true;
        Optional<PayoutAttempt> declaredNotSent = store.failedAttempt(shopId, payout.id, reference)
                .filter(attempt -> reviews.declaredNotSent(TransferKind.PAYOUT, shopId, reference)
                        .isPresent());
        if (declaredNotSent.isPresent()) {
            settled = late(payout, declaredNotSent.get());
        } else if (payout.attempt != null && payout.attempt.maybeSent) {
            var merchant = merchants.find(shopId);
            Reading reading = merchant.isEmpty() ? Reading.NONE : read(merchant.get(), payout);
            settled = reading.status != null && reading.status != OperationStatus.PENDING;
            if (settled) {
                apply(payout, reading);
                store.save(payout);
            }
        }
        store.release(payout);
        return settled;
    }

    /**
     * Un transfert que l'équipe a déclaré jamais parti existe chez Jèko. Si rien n'est peut-être parti depuis, il
     * redevient l'essai du reversement ; sinon l'argent est sans doute parti deux fois, et l'équipe est alertée.
     */
    private boolean late(Payout payout, PayoutAttempt declared) {
        PayoutAttempt current = payout.attempt;
        payout.attempt = declared;
        Reading reading = merchants
                .find(payout.shopId)
                .map(merchant -> read(merchant, payout))
                .orElse(Reading.NONE);
        if (reading.status == null) {
            LOG.error("Transfert {} annoncé après avoir été déclaré jamais parti, illisible", declared.reference);
            return false;
        }
        if (reading.status == OperationStatus.ERROR) {
            return true;
        }
        if (payout.status == PayoutStatus.PAID_OUT
                || payout.status == PayoutStatus.CANCELLED
                || (current != null && current.maybeSent)) {
            if (reading.status == OperationStatus.PENDING) {
                return false;
            }
            reviews.contradicted(TransferKind.PAYOUT, payout.id, declared.reference);
            return true;
        }
        if (current != null) {
            current.status = PayoutAttempt.Status.FAILED;
            current.errorCode = "not-sent";
        }
        declared.status = PayoutAttempt.Status.OPEN;
        declared.errorCode = null;
        apply(payout, reading);
        store.reattach(payout, current);
        return true;
    }

    /** @param observed ce que Jèko a répondu */
    record Reviewed(Payout payout, Observed observed) {}

    /**
     * Décision de l'équipe sur un reversement au sort incertain. Elle n'envoie jamais d'argent : au mieux elle permet
     * au propriétaire de relancer.
     *
     * @throws ReviewRejectedException décision refusée ; rien n'est modifié
     */
    Reviewed review(UUID shopId, UUID payoutId, ReviewRequest asked, Reviewer reviewer) {
        ReviewRequest request = asked.checked();
        requireInReview(store.find(shopId, payoutId)
                .orElseThrow(() -> new ReviewRejectedException(ReviewRejectedException.Reason.NOT_FOUND)));
        Payout payout = store.claim(shopId, payoutId, settings.lease())
                .orElseThrow(() -> new ReviewRejectedException(ReviewRejectedException.Reason.BUSY));
        try {
            // Un webhook ou une autre décision a pu passer avant la réservation.
            requireInReview(payout);
            PayoutAttempt attempt = payout.attempt;
            rules.checkAge(request, attempt.createdAt, attempt.lastSentAt);
            if (request.providerTransferId() != null) {
                attempt.providerTransferId = request.providerTransferId();
            }
            Reading reading = merchants
                    .find(shopId)
                    .map(merchant -> read(merchant, payout))
                    .orElse(Reading.NONE);
            Observed observed = rules.judge(request, reading.complete, reading.mismatched, reading.status);
            if (request.decision() == ReviewDecision.NOT_SENT) {
                attempt.status = PayoutAttempt.Status.FAILED;
                attempt.errorCode = "declared-not-sent";
                block(payout, BlockedReason.TRANSFER_REFUSED);
            } else if (reading.status != null) {
                apply(payout, reading);
            }
            store.saveReviewed(
                    payout,
                    new TransferReview(
                            TransferKind.PAYOUT,
                            shopId,
                            payoutId,
                            request.decision(),
                            observed,
                            attempt.reference,
                            attempt.providerTransferId,
                            request.reason(),
                            reviewer));
            return new Reviewed(payout, observed);
        } finally {
            store.release(payout);
        }
    }

    private static void requireInReview(Payout payout) {
        if (payout.status != PayoutStatus.BLOCKED || payout.blockedReason != BlockedReason.REVIEW_REQUIRED) {
            throw new ReviewRejectedException(ReviewRejectedException.Reason.NOT_IN_REVIEW);
        }
    }

    List<Payout> list(UUID shopId) {
        return store.list(shopId);
    }

    /**
     * Relance d'un reversement bloqué, une fois la cause corrigée.
     *
     * @return vide si la boutique n'a pas ce reversement
     * @throws NotRetryableException s'il n'est pas bloqué, ou si seule l'équipe peut le débloquer
     */
    Optional<Payout> retry(UUID shopId, UUID payoutId) {
        if (store.find(shopId, payoutId).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(store.retry(shopId, payoutId).orElseThrow(NotRetryableException::new));
    }

    static class NotRetryableException extends RuntimeException {}

    private void advance(Payout payout) {
        var merchant = merchants.find(payout.shopId);
        PayoutAttempt attempt = payout.attempt;
        if (attempt == null) {
            start(payout, merchant.orElse(null));
        } else if (payout.status == PayoutStatus.SUBMITTED) {
            follow(payout, merchant.orElse(null));
        } else if (sendable(payout, merchant.orElse(null))) {
            send(payout, merchant.orElseThrow());
        } else if (!attempt.maybeSent) {
            // Jamais parti et ne peut plus partir tel quel : on l'écarte et on repart de la situation actuelle.
            attempt.status = PayoutAttempt.Status.FAILED;
            attempt.errorCode = "not-sent";
            store.save(payout);
            payout.attempt = null;
            start(payout, merchant.orElse(null));
        } else {
            // Peut-être parti, mais plus question de le renvoyer : seulement le chercher.
            follow(payout, merchant.orElse(null));
        }
    }

    /** Aucun essai en cours : en ouvrir un, sauf empêchement. */
    private void start(Payout payout, MerchantKeys.Merchant merchant) {
        if (payout.status == PayoutStatus.PAID_OUT
                || payout.status == PayoutStatus.BLOCKED
                || payout.status == PayoutStatus.CANCELLED) {
            payout.nextAttemptAt = null;
        } else if (cancelled.contains(payout.shopId, payout.orderId)) {
            payout.status = PayoutStatus.CANCELLED;
            payout.nextAttemptAt = null;
        } else if (merchant == null || !merchant.ready() || merchant.payoutContactId() == null) {
            block(payout, BlockedReason.ACCOUNT_NOT_READY);
        } else if (held(merchant)) {
            payout.status = PayoutStatus.HOLD;
            payout.nextAttemptAt = merchant.payoutsHoldUntil();
        } else if (stillAbsent(payout, merchant)) {
            payout.attemptCount++;
            payout.checkCount = 0;
            payout.attempt =
                    PayoutAttempt.next(payout.attemptCount, merchant.payoutContactId(), payout.amount, clock.instant());
            send(payout, merchant);
            return;
        }
        store.save(payout);
    }

    /**
     * Relit, avant tout nouvel envoi, les essais que l'équipe a déclarés jamais partis : l'un d'eux a pu apparaître
     * depuis. Il redevient alors l'essai du reversement ; illisible, rien ne part.
     *
     * @return faux si rien ne doit partir maintenant ; le reversement est à enregistrer
     */
    private boolean stillAbsent(Payout payout, MerchantKeys.Merchant merchant) {
        for (String reference : reviews.referencesDeclaredNotSent(TransferKind.PAYOUT, payout.shopId, payout.id)) {
            Optional<PayoutAttempt> declared = store.failedAttempt(payout.shopId, payout.id, reference);
            if (declared.isEmpty()) {
                continue;
            }
            payout.attempt = declared.get();
            Reading reading = read(merchant, payout);
            if (reading.status == OperationStatus.SUCCESS || reading.status == OperationStatus.PENDING) {
                payout.attempt.status = PayoutAttempt.Status.OPEN;
                payout.attempt.errorCode = null;
                apply(payout, reading);
                LOG.warn(
                        "Reversement {} : le transfert {}, déclaré jamais parti, existe chez Jèko",
                        payout.id,
                        reference);
                return false;
            }
            payout.attempt = null;
            if (reading.status == null && !reading.complete) {
                LOG.error(
                        "Reversement {} retenu : l'essai {}, déclaré jamais parti, est illisible",
                        payout.id,
                        reference);
                payout.status = PayoutStatus.PENDING;
                payout.checkCount++;
                payout.nextAttemptAt = clock.instant().plus(delay(payout.checkCount));
                return false;
            }
        }
        return true;
    }

    private Duration delay(int checks) {
        List<Duration> delays = settings.checkDelays();
        return delays.get(Math.min(checks, delays.size()) - 1);
    }

    private boolean sendable(Payout payout, MerchantKeys.Merchant merchant) {
        return merchant != null
                && merchant.ready()
                && !held(merchant)
                && payout.attempt.contactId.equals(merchant.payoutContactId())
                && !cancelled.contains(payout.shopId, payout.orderId);
    }

    private boolean held(MerchantKeys.Merchant merchant) {
        return merchant.payoutsHoldUntil() != null && clock.instant().isBefore(merchant.payoutsHoldUntil());
    }

    /** Envoie, ou renvoie à l'identique, l'essai ouvert. */
    private void send(Payout payout, MerchantKeys.Merchant merchant) {
        PayoutAttempt attempt = payout.attempt;
        boolean resend = attempt.maybeSent;
        // Écrit avant l'appel : après une panne, l'essai est connu et sera renvoyé avec la même référence.
        attempt.maybeSent = true;
        attempt.lastSentAt = clock.instant();
        payout.status = PayoutStatus.SUBMITTING;
        payout.nextAttemptAt = clock.instant();
        store.save(payout);

        Transfer transfer;
        try {
            transfer = jeko.createTransfer(
                    merchant.key(),
                    new NewTransfer(
                            attempt.reference,
                            attempt.contactId,
                            new Money(attempt.amount, payout.currency),
                            "Commande " + payout.orderNumber));
        } catch (TransferAlreadyExistsException e) {
            follow(payout, merchant);
            return;
        } catch (JekoException e) {
            failedCall(payout, merchant, resend, e);
            return;
        }
        attempt.providerTransferId = transfer.id();
        apply(
                payout,
                new Reading(
                        true,
                        false,
                        transfer.status(),
                        transfer.fees() == null ? null : transfer.fees().amount()));
        store.save(payout);
    }

    private void failedCall(Payout payout, MerchantKeys.Merchant merchant, boolean resend, JekoException e) {
        LOG.warn("Reversement {} : {}", payout.id, e.getMessage());
        if (e.outcome() == JekoException.Outcome.NOT_SENT) {
            // Un renvoi qui ne part pas ne dit rien du premier envoi.
            payout.attempt.maybeSent = resend;
            unresolved(payout, resend ? PayoutStatus.UNKNOWN : PayoutStatus.PENDING);
        } else if (e.outcome() == JekoException.Outcome.UNKNOWN || e.status() == REQUEST_TIMEOUT) {
            unresolved(payout, PayoutStatus.UNKNOWN);
        } else if (!resend) {
            refused(payout, e.errorId());
        } else {
            // Le refus d'un renvoi peut venir du premier transfert lui-même (solde déjà débité).
            Reading reading = read(merchant, payout);
            boolean old = clock.instant().isAfter(payout.attempt.createdAt.plus(settings.absentAfter()));
            if (reading.status != null) {
                apply(payout, reading);
            } else if (reading.complete && old && !INSUFFICIENT_BALANCE.equals(e.errorId())) {
                toReview(payout, e.errorId());
            } else {
                // Un solde insuffisant ne conclut jamais : le premier transfert l'a peut-être débité.
                unresolved(payout, PayoutStatus.UNKNOWN);
            }
        }
        store.save(payout);
    }

    /** Lit le résultat d'un essai peut-être parti, sans rien envoyer. */
    private void follow(Payout payout, MerchantKeys.Merchant merchant) {
        if (merchant == null) {
            LOG.error("Reversement {} illisible : la boutique {} n'a plus de clé", payout.id, payout.shopId);
            unresolved(payout, waiting(payout));
        } else {
            Reading reading = read(merchant, payout);
            if (reading.status == null) {
                unresolved(payout, waiting(payout));
            } else {
                apply(payout, reading);
            }
        }
        store.save(payout);
    }

    private static PayoutStatus waiting(Payout payout) {
        return payout.status == PayoutStatus.SUBMITTED ? PayoutStatus.SUBMITTED : PayoutStatus.UNKNOWN;
    }

    /**
     * @param complete Jèko a répondu : sans statut, le transfert n'existe pas dans sa liste
     * @param mismatched un transfert a été lu, mais ce n'est pas celui de l'ordre donné
     * @param status {@code null} si le transfert n'a pas été trouvé ou lu
     */
    private record Reading(boolean complete, boolean mismatched, OperationStatus status, Long fees) {
        static final Reading NONE = new Reading(false, false, null, null);
        static final Reading MISMATCH = new Reading(false, true, null, null);
    }

    /** Un identifiant que Jèko ne connaît pas ; sans identifiant, son refus ne dit rien du transfert. */
    private static boolean unknownId(String providerTransferId, JekoException e) {
        return providerTransferId != null && (e.status() == 404 || e.status() == 400);
    }

    private Reading read(MerchantKeys.Merchant merchant, Payout payout) {
        PayoutAttempt attempt = payout.attempt;
        try {
            if (attempt.providerTransferId != null) {
                Transfer transfer = jeko.transfer(merchant.key(), attempt.providerTransferId);
                return matching(
                        payout,
                        attempt.reference.equals(transfer.reference()),
                        transfer.amount(),
                        transfer.status(),
                        transfer.fees());
            }
            Optional<Transaction> found = jeko.findTransfer(
                    merchant.key(), attempt.reference, LocalDate.ofInstant(attempt.createdAt, ZoneOffset.UTC));
            if (found.isEmpty()) {
                return new Reading(true, false, null, null);
            }
            Transaction transaction = found.get();
            return matching(payout, true, transaction.amount(), transaction.status(), transaction.fees());
        } catch (JekoException e) {
            LOG.warn("Reversement {} à relire : {}", payout.id, e.getMessage());
            return unknownId(attempt.providerTransferId, e) ? Reading.MISMATCH : Reading.NONE;
        }
    }

    private Reading matching(Payout payout, boolean sameReference, Money amount, OperationStatus status, Money fees) {
        if (!sameReference
                || amount.amount() != payout.attempt.amount
                || !amount.currency().equals(payout.currency)) {
            LOG.error("Le transfert lu pour le reversement {} ne correspond pas à l'ordre donné", payout.id);
            return Reading.MISMATCH;
        }
        return new Reading(true, false, status, fees == null ? null : fees.amount());
    }

    private void apply(Payout payout, Reading reading) {
        PayoutAttempt attempt = payout.attempt;
        payout.blockedReason = null;
        switch (reading.status) {
            case SUCCESS -> {
                attempt.status = PayoutAttempt.Status.SUCCEEDED;
                payout.status = PayoutStatus.PAID_OUT;
                payout.providerFeeAmount = reading.fees;
                payout.paidAt = clock.instant();
                payout.nextAttemptAt = null;
            }
            case PENDING -> unresolved(payout, PayoutStatus.SUBMITTED);
            // Échec confirmé : seul cas, avec le refus, où un nouvel essai est permis.
            case ERROR -> {
                attempt.status = PayoutAttempt.Status.FAILED;
                attempt.errorCode = "transfer-error";
                payout.failureCount++;
                List<Duration> delays = settings.retryDelays();
                if (payout.failureCount > delays.size()) {
                    block(payout, BlockedReason.FAILED_TOO_OFTEN);
                } else {
                    payout.status = PayoutStatus.PENDING;
                    payout.nextAttemptAt = clock.instant().plus(delays.get(payout.failureCount - 1));
                }
            }
        }
    }

    private void refused(Payout payout, String errorId) {
        payout.attempt.status = PayoutAttempt.Status.FAILED;
        payout.attempt.errorCode = errorId;
        block(
                payout,
                switch (errorId) {
                    case "cash_out_compliance_level_required" -> BlockedReason.COMPLIANCE_REQUIRED;
                    case INSUFFICIENT_BALANCE -> BlockedReason.INSUFFICIENT_BALANCE;
                    default -> BlockedReason.TRANSFER_REFUSED;
                });
    }

    /**
     * Introuvable chez Jèko mais refusé au renvoi : rien ne prouve que le premier envoi a échoué. L'essai reste ouvert,
     * aucun autre ne peut partir, et seule l'équipe peut débloquer. Un webhook peut encore apporter le résultat.
     */
    private static void toReview(Payout payout, String errorId) {
        payout.attempt.errorCode = errorId;
        block(payout, BlockedReason.REVIEW_REQUIRED);
        LOG.error(
                "Reversement {} à vérifier par l'équipe (référence {}, refus {})",
                payout.id,
                payout.attempt.reference,
                errorId);
    }

    private static void block(Payout payout, BlockedReason reason) {
        payout.status = PayoutStatus.BLOCKED;
        payout.blockedReason = reason;
        payout.nextAttemptAt = null;
    }

    /** Pas de résultat : revenir plus tard, sans jamais abandonner un essai peut-être parti. */
    private void unresolved(Payout payout, PayoutStatus status) {
        payout.status = status;
        payout.checkCount++;
        Instant now = clock.instant();
        payout.nextAttemptAt = now.plus(delay(payout.checkCount));
        if (now.isAfter(payout.attempt.createdAt.plus(settings.alertAfter()))) {
            LOG.error(
                    "Reversement {} toujours sans résultat ({}, référence {})",
                    payout.id,
                    status,
                    payout.attempt.reference);
        }
    }
}
