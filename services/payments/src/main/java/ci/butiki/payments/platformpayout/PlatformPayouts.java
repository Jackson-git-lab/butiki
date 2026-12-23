package ci.butiki.payments.platformpayout;

import ci.butiki.payments.account.PlatformAccounts;
import ci.butiki.payments.jeko.JekoException;
import ci.butiki.payments.jeko.JekoMerchant;
import ci.butiki.payments.jeko.MerchantKey;
import ci.butiki.payments.jeko.Money;
import ci.butiki.payments.jeko.NewTransfer;
import ci.butiki.payments.jeko.OperationStatus;
import ci.butiki.payments.jeko.Transaction;
import ci.butiki.payments.jeko.Transfer;
import ci.butiki.payments.jeko.TransferAlreadyExistsException;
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
 * Virement quotidien des abonnements encaissés par Butiki vers son propre Wave. Même discipline que les reversements
 * aux commerçants : un essai est enregistré avant d'être envoyé et reste ouvert tant que Jèko n'a pas confirmé son
 * échec ; sans réponse, la <strong>même</strong> demande est renvoyée avec la même référence. L'argent ne part que
 * vers le contact de Butiki.
 */
@Service
class PlatformPayouts {

    private static final Logger LOG = LoggerFactory.getLogger(PlatformPayouts.class);
    /** Réponse 4xx qui ne dit pas que la demande a été refusée. */
    private static final int REQUEST_TIMEOUT = 408;

    private static final String INSUFFICIENT_BALANCE = "insufficient_balance";

    private final PlatformPayoutStore store;
    private final PlatformAccounts accounts;
    private final PlatformContacts contacts;
    private final JekoMerchant jeko;
    private final TransferReviews reviews;
    private final ReviewRules rules;
    private final PlatformPayoutProperties settings;
    private final Clock clock;

    PlatformPayouts(
            PlatformPayoutStore store,
            PlatformAccounts accounts,
            PlatformContacts contacts,
            JekoMerchant jeko,
            TransferReviews reviews,
            ReviewRules rules,
            PlatformPayoutProperties settings,
            Clock clock) {
        this.store = store;
        this.accounts = accounts;
        this.contacts = contacts;
        this.jeko = jeko;
        this.reviews = reviews;
        this.rules = rules;
        this.settings = settings;
        this.clock = clock;
    }

    /** Prépare le virement du jour de chaque pays dont l'heure de passage est venue. */
    void planDue() {
        Instant now = clock.instant();
        for (String country : accounts.payoutCountries()) {
            var zone = settings.zone(country);
            if (zone.isEmpty()) {
                LOG.error("Pays {} sans fuseau horaire : virement quotidien impossible", country);
                continue;
            }
            var local = now.atZone(zone.get());
            if (local.toLocalTime().isBefore(settings.runAt())) {
                continue;
            }
            plan(country, local.toLocalDate());
        }
    }

    /** @return les virements créés pour ce jour local */
    List<UUID> plan(String country, LocalDate day) {
        String currency = accounts.find(country).orElseThrow().currency();
        List<UUID> created = store.plan(country, currency, day, settings.maxAmount());
        if (!created.isEmpty()) {
            LOG.info("Virement quotidien {} {} : {} part(s) préparée(s)", country, day, created.size());
        }
        return created;
    }

    /** Traite le prochain virement dont l'heure est venue ; faux s'il n'y en a pas. */
    boolean processDue() {
        Optional<PlatformPayout> due = store.claimDue(settings.lease());
        due.ifPresent(payout -> {
            try {
                advance(payout);
                store.release(payout);
            } catch (RuntimeException e) {
                // La ligne reste réservée : elle reviendra à la fin de la réservation, pas tout de suite.
                LOG.error("Virement {} non traité", payout.id, e);
            }
        });
        return due.isPresent();
    }

    /**
     * Un transfert que l'équipe a déclaré jamais parti est annoncé terminé. Si rien n'est peut-être parti depuis, il
     * redevient l'essai du virement ; sinon l'argent est sans doute parti deux fois, et l'équipe est alertée. Les autres
     * transferts sont suivis par la tâche planifiée.
     *
     * @return faux s'il faudra recommencer : virement occupé ou résultat pas encore lisible
     */
    boolean notified(String reference) {
        Optional<UUID> id = store.findNotified(reference);
        if (id.isEmpty()) {
            return true;
        }
        Optional<PlatformPayout> claimed = store.claim(id.get(), settings.lease());
        if (claimed.isEmpty()) {
            return false;
        }
        PlatformPayout payout = claimed.get();
        try {
            // Lu après la réservation : une décision en cours a pu passer. Un essai déjà rattaché n'est plus échoué.
            return store.failedAttempt(payout.id, reference)
                    .filter(attempt -> reviews.declaredNotSent(TransferKind.PLATFORM_PAYOUT, null, reference)
                            .isPresent())
                    .map(declared -> late(payout, declared))
                    .orElse(true);
        } finally {
            store.release(payout);
        }
    }

    private boolean late(PlatformPayout payout, PlatformPayoutAttempt declared) {
        PlatformPayoutAttempt current = payout.attempt;
        payout.attempt = declared;
        Reading reading = accounts.find(payout.country)
                .map(platform -> read(platform.key(), payout))
                .orElse(Reading.NONE);
        if (reading.status == null) {
            LOG.error("Transfert {} annoncé après avoir été déclaré jamais parti, illisible", declared.reference);
            return false;
        }
        if (reading.status == OperationStatus.ERROR) {
            return true;
        }
        if (payout.status == PlatformPayoutStatus.PAID_OUT || (current != null && current.maybeSent)) {
            if (reading.status == OperationStatus.PENDING) {
                return false;
            }
            reviews.contradicted(TransferKind.PLATFORM_PAYOUT, payout.id, declared.reference);
            return true;
        }
        if (current != null) {
            current.status = PlatformPayoutAttempt.Status.FAILED;
            current.errorCode = "not-sent";
        }
        declared.status = PlatformPayoutAttempt.Status.OPEN;
        declared.errorCode = null;
        apply(payout, reading);
        store.reattach(payout, current);
        return true;
    }

    /** @param observed ce que Jèko a répondu */
    record Reviewed(PlatformPayout payout, Observed observed) {}

    /**
     * Décision de l'équipe sur un virement au sort incertain. Elle n'envoie jamais d'argent.
     *
     * @throws ReviewRejectedException décision refusée ; rien n'est modifié
     */
    Reviewed review(UUID payoutId, ReviewRequest asked, Reviewer reviewer) {
        ReviewRequest request = asked.checked();
        requireInReview(find(payoutId));
        PlatformPayout payout = store.claim(payoutId, settings.lease())
                .orElseThrow(() -> new ReviewRejectedException(ReviewRejectedException.Reason.BUSY));
        try {
            // Une autre décision a pu passer avant la réservation.
            requireInReview(payout);
            PlatformPayoutAttempt attempt = payout.attempt;
            rules.checkAge(request, attempt.createdAt, attempt.lastSentAt);
            if (request.providerTransferId() != null) {
                attempt.providerTransferId = request.providerTransferId();
            }
            Reading reading = accounts.find(payout.country)
                    .map(platform -> read(platform.key(), payout))
                    .orElse(Reading.NONE);
            Observed observed = rules.judge(request, reading.complete, reading.mismatched, reading.status);
            if (request.decision() == ReviewDecision.NOT_SENT) {
                attempt.status = PlatformPayoutAttempt.Status.FAILED;
                attempt.errorCode = "declared-not-sent";
                block(payout, PlatformBlockedReason.TRANSFER_REFUSED);
            } else if (reading.status != null) {
                apply(payout, reading);
            }
            store.saveReviewed(
                    payout,
                    new TransferReview(
                            TransferKind.PLATFORM_PAYOUT,
                            null,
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

    /**
     * Relance d'un virement bloqué, une fois la cause corrigée. Il n'a pas de commerçant pour le faire ; son seul
     * destinataire reste le contact configuré, avec sa retenue après un changement de numéro.
     *
     * @throws ReviewRejectedException virement inconnu, pas bloqué, ou au sort incertain
     */
    PlatformPayout retry(UUID payoutId, String text, Reviewer reviewer) {
        String reason = ReviewRequest.reason(text);
        find(payoutId);
        return store.retry(payoutId, reason, reviewer)
                .orElseThrow(() -> new ReviewRejectedException(ReviewRejectedException.Reason.NOT_RETRYABLE));
    }

    private PlatformPayout find(UUID payoutId) {
        return store.find(payoutId)
                .orElseThrow(() -> new ReviewRejectedException(ReviewRejectedException.Reason.NOT_FOUND));
    }

    private static void requireInReview(PlatformPayout payout) {
        if (payout.status != PlatformPayoutStatus.BLOCKED
                || payout.blockedReason != PlatformBlockedReason.REVIEW_REQUIRED) {
            throw new ReviewRejectedException(ReviewRejectedException.Reason.NOT_IN_REVIEW);
        }
    }

    private void advance(PlatformPayout payout) {
        Optional<PlatformAccounts.Platform> platform = accounts.find(payout.country);
        PlatformPayoutAttempt attempt = payout.attempt;
        if (platform.isEmpty()) {
            LOG.error("Virement {} : plus de compte Jèko de Butiki pour {}", payout.id, payout.country);
            retryLater(payout);
        } else if (attempt == null) {
            start(payout, platform.get());
        } else if (payout.status == PlatformPayoutStatus.SUBMITTED) {
            follow(payout, platform.get().key());
        } else if (sendable(payout)) {
            send(payout, platform.get().key());
        } else if (!attempt.maybeSent) {
            // Jamais parti et ne peut plus partir tel quel : on l'écarte et on repart de la situation actuelle.
            attempt.status = PlatformPayoutAttempt.Status.FAILED;
            attempt.errorCode = "not-sent";
            store.save(payout);
            payout.attempt = null;
            start(payout, platform.get());
        } else {
            // Peut-être parti, mais plus question de le renvoyer : seulement le chercher.
            follow(payout, platform.get().key());
        }
    }

    /** Aucun essai en cours : en ouvrir un, sauf empêchement. */
    private void start(PlatformPayout payout, PlatformAccounts.Platform platform) {
        if (payout.status == PlatformPayoutStatus.PAID_OUT || payout.status == PlatformPayoutStatus.BLOCKED) {
            payout.nextAttemptAt = null;
            store.save(payout);
            return;
        }
        switch (contacts.resolve(payout.country)) {
            case PlatformContacts.Ready ready -> {
                if (!stillAbsent(payout, platform.key())) {
                    store.save(payout);
                    return;
                }
                payout.attemptCount++;
                payout.checkCount = 0;
                payout.attempt = PlatformPayoutAttempt.next(
                        payout.attemptCount, ready.contactId(), payout.amount, clock.instant());
                send(payout, platform.key());
            }
            case PlatformContacts.Held held -> {
                payout.status = PlatformPayoutStatus.PENDING;
                payout.nextAttemptAt = held.until();
                store.save(payout);
            }
            case PlatformContacts.Unavailable ignored -> {
                retryLater(payout);
            }
        }
    }

    /**
     * Relit, avant tout nouvel envoi, les essais que l'équipe a déclarés jamais partis : l'un d'eux a pu apparaître
     * depuis. Il redevient alors l'essai du virement ; illisible, rien ne part.
     *
     * @return faux si rien ne doit partir maintenant ; le virement est à enregistrer
     */
    private boolean stillAbsent(PlatformPayout payout, MerchantKey key) {
        for (String reference : reviews.referencesDeclaredNotSent(TransferKind.PLATFORM_PAYOUT, null, payout.id)) {
            Optional<PlatformPayoutAttempt> declared = store.failedAttempt(payout.id, reference);
            if (declared.isEmpty()) {
                continue;
            }
            payout.attempt = declared.get();
            Reading reading = read(key, payout);
            if (reading.status == OperationStatus.SUCCESS || reading.status == OperationStatus.PENDING) {
                payout.attempt.status = PlatformPayoutAttempt.Status.OPEN;
                payout.attempt.errorCode = null;
                apply(payout, reading);
                LOG.warn("Virement {} : le transfert {}, déclaré jamais parti, existe chez Jèko", payout.id, reference);
                return false;
            }
            payout.attempt = null;
            if (reading.status == null && !reading.complete) {
                LOG.error("Virement {} retenu : l'essai {}, déclaré jamais parti, est illisible", payout.id, reference);
                payout.status = PlatformPayoutStatus.PENDING;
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

    private void retryLater(PlatformPayout payout) {
        payout.nextAttemptAt = clock.instant().plus(settings.contactRetry());
        store.save(payout);
    }

    /** Le contact enregistré dans l'essai est toujours celui de Butiki, et rien ne le retient. */
    private boolean sendable(PlatformPayout payout) {
        return contacts.resolve(payout.country) instanceof PlatformContacts.Ready ready
                && ready.contactId().equals(payout.attempt.contactId);
    }

    /** Envoie, ou renvoie à l'identique, l'essai ouvert. */
    private void send(PlatformPayout payout, MerchantKey key) {
        PlatformPayoutAttempt attempt = payout.attempt;
        boolean resend = attempt.maybeSent;
        // Écrit avant l'appel : après une panne, l'essai est connu et sera renvoyé avec la même référence.
        attempt.maybeSent = true;
        attempt.lastSentAt = clock.instant();
        payout.status = PlatformPayoutStatus.SUBMITTING;
        payout.nextAttemptAt = clock.instant();
        store.save(payout);

        Transfer transfer;
        try {
            transfer = jeko.createTransfer(
                    key,
                    new NewTransfer(
                            attempt.reference,
                            attempt.contactId,
                            new Money(attempt.amount, payout.currency),
                            "Abonnements " + payout.businessDay));
        } catch (TransferAlreadyExistsException e) {
            follow(payout, key);
            return;
        } catch (JekoException e) {
            failedCall(payout, key, resend, e);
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

    private void failedCall(PlatformPayout payout, MerchantKey key, boolean resend, JekoException e) {
        LOG.warn("Virement {} : {}", payout.id, e.getMessage());
        if (e.outcome() == JekoException.Outcome.NOT_SENT) {
            // Un renvoi qui ne part pas ne dit rien du premier envoi.
            payout.attempt.maybeSent = resend;
            unresolved(payout, resend ? PlatformPayoutStatus.UNKNOWN : PlatformPayoutStatus.PENDING);
        } else if (e.outcome() == JekoException.Outcome.UNKNOWN || e.status() == REQUEST_TIMEOUT) {
            unresolved(payout, PlatformPayoutStatus.UNKNOWN);
        } else if (!resend) {
            refused(payout, e.errorId());
        } else {
            // Le refus d'un renvoi peut venir du premier transfert lui-même (solde déjà débité).
            Reading reading = read(key, payout);
            boolean old = clock.instant().isAfter(payout.attempt.createdAt.plus(settings.absentAfter()));
            if (reading.status != null) {
                apply(payout, reading);
            } else if (reading.complete && old && !INSUFFICIENT_BALANCE.equals(e.errorId())) {
                toReview(payout, e.errorId());
            } else {
                // Un solde insuffisant ne conclut jamais : le premier transfert l'a peut-être débité.
                unresolved(payout, PlatformPayoutStatus.UNKNOWN);
            }
        }
        store.save(payout);
    }

    /** Lit le résultat d'un essai peut-être parti, sans rien envoyer. */
    private void follow(PlatformPayout payout, MerchantKey key) {
        Reading reading = read(key, payout);
        if (reading.status == null) {
            unresolved(
                    payout,
                    payout.status == PlatformPayoutStatus.SUBMITTED
                            ? PlatformPayoutStatus.SUBMITTED
                            : PlatformPayoutStatus.UNKNOWN);
        } else {
            apply(payout, reading);
        }
        store.save(payout);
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

    private Reading read(MerchantKey key, PlatformPayout payout) {
        PlatformPayoutAttempt attempt = payout.attempt;
        try {
            if (attempt.providerTransferId != null) {
                Transfer transfer = jeko.transfer(key, attempt.providerTransferId);
                return matching(
                        payout,
                        attempt.reference.equals(transfer.reference()),
                        transfer.amount(),
                        transfer.status(),
                        transfer.fees());
            }
            Optional<Transaction> found =
                    jeko.findTransfer(key, attempt.reference, LocalDate.ofInstant(attempt.createdAt, ZoneOffset.UTC));
            if (found.isEmpty()) {
                return new Reading(true, false, null, null);
            }
            Transaction transaction = found.get();
            return matching(payout, true, transaction.amount(), transaction.status(), transaction.fees());
        } catch (JekoException e) {
            LOG.warn("Virement {} à relire : {}", payout.id, e.getMessage());
            return unknownId(attempt.providerTransferId, e) ? Reading.MISMATCH : Reading.NONE;
        }
    }

    private Reading matching(
            PlatformPayout payout, boolean sameReference, Money amount, OperationStatus status, Money fees) {
        if (!sameReference
                || amount.amount() != payout.attempt.amount
                || !amount.currency().equals(payout.currency)) {
            LOG.error("Le transfert lu pour le virement {} ne correspond pas à l'ordre donné", payout.id);
            return Reading.MISMATCH;
        }
        return new Reading(true, false, status, fees == null ? null : fees.amount());
    }

    private void apply(PlatformPayout payout, Reading reading) {
        PlatformPayoutAttempt attempt = payout.attempt;
        payout.blockedReason = null;
        switch (reading.status) {
            case SUCCESS -> {
                attempt.status = PlatformPayoutAttempt.Status.SUCCEEDED;
                payout.status = PlatformPayoutStatus.PAID_OUT;
                payout.providerFeeAmount = reading.fees;
                payout.paidAt = clock.instant();
                payout.nextAttemptAt = null;
            }
            case PENDING -> unresolved(payout, PlatformPayoutStatus.SUBMITTED);
            // Échec confirmé : seul cas, avec le refus, où un nouvel essai est permis.
            case ERROR -> {
                attempt.status = PlatformPayoutAttempt.Status.FAILED;
                attempt.errorCode = "transfer-error";
                payout.failureCount++;
                List<Duration> delays = settings.retryDelays();
                if (payout.failureCount > delays.size()) {
                    block(payout, PlatformBlockedReason.FAILED_TOO_OFTEN);
                } else {
                    payout.status = PlatformPayoutStatus.PENDING;
                    payout.nextAttemptAt = clock.instant().plus(delays.get(payout.failureCount - 1));
                }
            }
        }
    }

    private void refused(PlatformPayout payout, String errorId) {
        payout.attempt.status = PlatformPayoutAttempt.Status.FAILED;
        payout.attempt.errorCode = errorId;
        block(
                payout,
                switch (errorId) {
                    case "cash_out_compliance_level_required" -> PlatformBlockedReason.COMPLIANCE_REQUIRED;
                    case INSUFFICIENT_BALANCE -> PlatformBlockedReason.INSUFFICIENT_BALANCE;
                    default -> PlatformBlockedReason.TRANSFER_REFUSED;
                });
    }

    /**
     * Introuvable chez Jèko mais refusé au renvoi : rien ne prouve que le premier envoi a échoué. L'essai reste ouvert,
     * aucun autre ne peut partir, et seule l'équipe peut trancher.
     */
    private static void toReview(PlatformPayout payout, String errorId) {
        payout.attempt.errorCode = errorId;
        block(payout, PlatformBlockedReason.REVIEW_REQUIRED);
        LOG.error(
                "Virement {} à vérifier par l'équipe (référence {}, refus {})",
                payout.id,
                payout.attempt.reference,
                errorId);
    }

    private static void block(PlatformPayout payout, PlatformBlockedReason reason) {
        payout.status = PlatformPayoutStatus.BLOCKED;
        payout.blockedReason = reason;
        payout.nextAttemptAt = null;
    }

    /** Pas de résultat : revenir plus tard, sans jamais abandonner un essai peut-être parti. */
    private void unresolved(PlatformPayout payout, PlatformPayoutStatus status) {
        payout.status = status;
        payout.checkCount++;
        Instant now = clock.instant();
        payout.nextAttemptAt = now.plus(delay(payout.checkCount));
        if (now.isAfter(payout.attempt.createdAt.plus(settings.alertAfter()))) {
            LOG.error(
                    "Virement {} toujours sans résultat ({}, référence {})",
                    payout.id,
                    status,
                    payout.attempt.reference);
        }
    }
}
