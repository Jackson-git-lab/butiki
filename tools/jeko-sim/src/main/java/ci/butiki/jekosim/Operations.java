package ci.butiki.jekosim;

import static ci.butiki.jekosim.SimState.map;

import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/** Ce qui fait bouger l'argent des magasins, et les notifications qui suivent. */
@Component
class Operations {

    private final SimState state;
    private final SimProperties properties;
    private final Faults faults;
    private final Webhooks webhooks;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

    Operations(SimState state, SimProperties properties, Faults faults, Webhooks webhooks) {
        this.state = state;
        this.properties = properties;
        this.faults = faults;
        this.webhooks = webhooks;
    }

    @PreDestroy
    void stop() {
        scheduler.shutdownNow();
    }

    /** Le client paie : tout de suite, ou plus tard si un retard est demandé. */
    void pay(String paymentId, String payerNumber, Long otherAmountCents) {
        var mismatch = faults.take(Faults.Type.AMOUNT_MISMATCH);
        Long amount = otherAmountCents != null
                ? otherAmountCents
                : mismatch.map(Faults.Fault::amountCents).orElse(null);
        boolean shift = mismatch.isPresent() && amount == null;
        var delay = faults.take(Faults.Type.PAYMENT_DELAYED);
        Runnable success = () -> succeed(paymentId, payerNumber, amount, shift);
        if (delay.isPresent()) {
            later(Duration.ofSeconds(delay.get().delaySeconds()), success);
        } else {
            success.run();
        }
    }

    void fail(String paymentId) {
        synchronized (state) {
            var payment = state.paymentRequests.get(paymentId);
            if (payment != null && "pending".equals(payment.status)) {
                payment.status = "error";
                payment.errorReason = "payment_failed";
                // Jèko n'envoie aucun webhook pour un paiement échoué.
            }
        }
    }

    private void succeed(String paymentId, String payerNumber, Long amountCents, boolean shift) {
        synchronized (state) {
            var payment = state.paymentRequests.get(paymentId);
            if (payment == null || !"pending".equals(payment.status)) {
                return;
            }
            long amount = amountCents != null ? amountCents : payment.amountCents + (shift ? 100 : 0);
            var transaction = new SimState.Transaction();
            transaction.businessId = payment.businessId;
            transaction.storeId = payment.storeId;
            transaction.type = "payment";
            transaction.status = "success";
            transaction.amountCents = amount;
            transaction.feeCents = Money.fee(amount, payment.feeBps);
            transaction.paymentMethod = payment.paymentMethod;
            transaction.counterpartLabel = "Client de test";
            transaction.counterpartIdentifier = payerNumber;
            transaction.description = "Paiement " + payment.reference;
            transaction.reference = payment.reference;
            transaction.createdAt = SimState.now();
            transaction.executedAt = transaction.createdAt;
            transaction.sourceId = payment.id;
            state.transactions.add(transaction);
            payment.transaction = transaction;
            payment.status = "success";
            state.business(payment.businessId).balance += amount - transaction.feeCents;
            notifyCompleted(transaction);
        }
    }

    Map<String, Object> transfer(SimState.Business business, MerchantController.NewTransfer body) {
        synchronized (state) {
            if (body.reference() != null
                    && state.transfers.values().stream()
                            .anyMatch(t -> t.businessId.equals(business.id)
                                    && body.reference().equals(t.reference))) {
                // Seul le statut 409 est documenté, pas l'identifiant d'erreur.
                throw new ApiException(409, "transfer_exists_with_reference", "Transfer already exists");
            }
            if (faults.take(Faults.Type.TRANSFER_COMPLIANCE_REQUIRED).isPresent()) {
                throw new ApiException(
                        400,
                        "cash_out_compliance_level_required",
                        "Higher verification is required to move money out of this account.");
            }
            var contact = state.contacts.get(body.contactId());
            if (contact == null || !contact.businessId().equals(business.id)) {
                throw new ApiException(404, "contact_not_found", "Contact not found");
            }
            if (faults.take(Faults.Type.TRANSFER_INVALID_NUMBER).isPresent()) {
                throw new ApiException(400, "transfer_failed", "Transfer failed to finish");
            }
            int bps = business.feeCatalogId == null
                    ? properties.defaultFeeBps()
                    : properties.feeCatalog().cashOutBps();
            long fee = Money.fee(body.amountCents(), bps);
            if (business.balance < body.amountCents() + fee) {
                throw new ApiException(400, "insufficient_balance", "Insufficient balance");
            }
            business.balance -= body.amountCents() + fee;

            var transaction = new SimState.Transaction();
            transaction.businessId = business.id;
            transaction.storeId = business.storeId;
            transaction.type = "transfer";
            transaction.status = "pending";
            transaction.amountCents = body.amountCents();
            transaction.feeCents = fee;
            transaction.paymentMethod = contact.paymentMethod();
            transaction.counterpartLabel = contact.name();
            transaction.counterpartIdentifier = contact.identifier().get("number");
            transaction.description = body.description();
            transaction.reference = body.reference();
            transaction.createdAt = SimState.now();

            var transfer = new SimState.Transfer();
            transfer.businessId = business.id;
            transfer.storeId = business.storeId;
            transfer.contactId = contact.id();
            transfer.reference = body.reference();
            transfer.description = body.description();
            transfer.createdAt = transaction.createdAt;
            transfer.transaction = transaction;
            transaction.sourceId = transfer.id;
            state.transfers.put(transfer.id, transfer);
            state.transactions.add(transaction);

            boolean refused = faults.take(Faults.Type.TRANSFER_ERROR).isPresent();
            Map<String, Object> accepted = transfer.view();
            later(properties.transferDelay(), () -> settle(transaction, refused));
            return accepted;
        }
    }

    private void settle(SimState.Transaction transaction, boolean refused) {
        synchronized (state) {
            transaction.status = refused ? "error" : "success";
            transaction.executedAt = SimState.now();
            if (refused) {
                state.business(transaction.businessId).balance += transaction.amountCents + transaction.feeCents;
            }
            notifyCompleted(transaction);
        }
    }

    boolean completeCompliance(String id, boolean succeeded) {
        synchronized (state) {
            var compliance = state.compliances.get(id);
            if (compliance == null || !"pending".equals(compliance.status)) {
                return false;
            }
            compliance.status = succeeded ? "succeeded" : "failed";
            if (succeeded && "kyc".equals(compliance.type)) {
                state.business(compliance.businessId).kycSucceeded = true;
            }
            webhooks.publish(
                    compliance.businessId,
                    "COMPLIANCE_VERIFICATION_COMPLETED",
                    map(
                            "id", compliance.id,
                            "type", compliance.type,
                            "status", compliance.status,
                            "merchantBusinessId", compliance.businessId));
            return true;
        }
    }

    private void notifyCompleted(SimState.Transaction transaction) {
        var business = state.business(transaction.businessId);
        Map<String, Object> details = map("id", transaction.sourceId);
        if (transaction.reference != null) {
            details.put("reference", transaction.reference);
        }
        webhooks.publish(
                transaction.businessId,
                "TRANSACTION_COMPLETED",
                map(
                        "id", transaction.id,
                        "amount", Money.xof(transaction.amountCents),
                        "fees", Money.xof(transaction.feeCents),
                        "status", transaction.status,
                        "counterpartLabel", transaction.counterpartLabel,
                        "counterpartIdentifier", transaction.counterpartIdentifier,
                        "paymentMethod", transaction.paymentMethod,
                        "transactionType", transaction.type,
                        "businessName", business.name,
                        "storeId", transaction.storeId,
                        "storeName", business.storeName,
                        "description", transaction.description,
                        "executedAt", transaction.executedAt,
                        "transactionDetails", details,
                        "walletAvailableBalance", Money.xof(business.balance)));
    }

    private void later(Duration delay, Runnable task) {
        int generation = state.generation();
        scheduler.schedule(
                () -> {
                    synchronized (state) {
                        if (generation == state.generation()) {
                            task.run();
                        }
                    }
                },
                delay.toMillis(),
                TimeUnit.MILLISECONDS);
    }
}
