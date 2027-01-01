package ci.butiki.payments.admin;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import ci.butiki.payments.account.AccountStatus;
import ci.butiki.payments.payment.PaymentStatus;
import ci.butiki.payments.payment.Purpose;
import ci.butiki.payments.payout.BlockedReason;
import ci.butiki.payments.payout.PayoutStatus;
import ci.butiki.payments.platformpayout.PlatformBlockedReason;
import ci.butiki.payments.platformpayout.PlatformPayoutStatus;
import ci.butiki.payments.refund.RefundBlockedReason;
import ci.butiki.payments.refund.RefundCause;
import ci.butiki.payments.refund.RefundMode;
import ci.butiki.payments.refund.RefundStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ce que l'équipe Butiki voit des paiements. Montants en unités mineures. Jamais de numéro complet, de valeur chiffrée,
 * d'empreinte, de clé ni de contact Jèko ; les références de Jèko servent à chercher dans son tableau de bord.
 */
final class AdminViews {

    private AdminViews() {}

    record AdminTransferSummary(
            @Schema(requiredMode = REQUIRED, description = "Nombre de transferts bloqués, par cause")
            Map<String, Long> blocked,

            @Schema(requiredMode = REQUIRED, description = "Envoyés ou incertains depuis trop longtemps")
            long stuck) {}

    record AdminSummary(
            @Schema(requiredMode = REQUIRED) AdminTransferSummary payouts,
            @Schema(requiredMode = REQUIRED) AdminTransferSummary refunds,
            @Schema(requiredMode = REQUIRED) AdminTransferSummary platformPayouts,

            @Schema(requiredMode = REQUIRED, description = "Paiements reçus pour un autre montant")
            long amountMismatches,

            @Schema(requiredMode = REQUIRED, description = "Paiements de commande ni reversés ni remboursés")
            long orphanPayments,

            @Schema(requiredMode = REQUIRED, description = "Écarts ouverts avec les relevés de Jèko")
            long statementGaps,

            @Schema(requiredMode = REQUIRED, description = "Dossiers de risque ouverts")
            long openRiskCases,

            @Schema(nullable = true, description = "Dernier rapprochement de l'instance qui répond")
            Instant lastReconciliationAt) {}

    record AdminAccount(
            @Schema(requiredMode = REQUIRED) UUID shopId,
            @Schema(requiredMode = REQUIRED) String country,
            @Schema(requiredMode = REQUIRED) AccountStatus status,
            @Schema(requiredMode = REQUIRED) Instant updatedAt) {}

    record AdminAccountPage(
            @Schema(requiredMode = REQUIRED) List<AdminAccount> items,
            @Schema(requiredMode = REQUIRED) boolean hasMore,
            @Schema(requiredMode = REQUIRED) int limit,
            @Schema(requiredMode = REQUIRED) int offset) {}

    record AdminTransaction(
            @Schema(requiredMode = REQUIRED) UUID id,
            @Schema(requiredMode = REQUIRED) UUID shopId,
            @Schema(nullable = true) String shopName,
            @Schema(requiredMode = REQUIRED) Purpose purpose,
            @Schema(requiredMode = REQUIRED) UUID orderId,
            @Schema(requiredMode = REQUIRED) String orderNumber,
            @Schema(requiredMode = REQUIRED) int attempt,
            @Schema(requiredMode = REQUIRED) PaymentStatus status,
            @Schema(requiredMode = REQUIRED) String currency,
            @Schema(requiredMode = REQUIRED) long merchantAmount,
            @Schema(requiredMode = REQUIRED) long grossAmount,
            @Schema(nullable = true) Long paidAmount,
            @Schema(requiredMode = REQUIRED) String reference,
            @Schema(requiredMode = REQUIRED) Instant createdAt) {}

    record AdminTransactionPage(
            @Schema(requiredMode = REQUIRED) List<AdminTransaction> items,
            @Schema(requiredMode = REQUIRED) boolean hasMore,
            @Schema(requiredMode = REQUIRED) int limit,
            @Schema(requiredMode = REQUIRED) int offset) {}

    record AdminPayment(
            @Schema(requiredMode = REQUIRED) AdminTransaction transaction,
            @Schema(requiredMode = REQUIRED) long feeAmount,
            @Schema(nullable = true) Long providerFeeAmount,
            @Schema(nullable = true) String providerRequestId,
            @Schema(nullable = true) String providerTransactionId,
            @Schema(nullable = true) String payerNumberMasked,
            @Schema(nullable = true) String platformCountry,
            @Schema(nullable = true) String failureReason,
            @Schema(requiredMode = REQUIRED) boolean late,
            @Schema(requiredMode = REQUIRED) Instant deadlineAt,
            @Schema(nullable = true) Instant requestedAt,
            @Schema(nullable = true) Instant lastCheckedAt) {}

    record AdminJournalEntry(
            @Schema(requiredMode = REQUIRED) String type,
            @Schema(requiredMode = REQUIRED) Map<String, Object> detail,
            @Schema(requiredMode = REQUIRED) Instant at) {}

    record AdminTransferAttempt(
            @Schema(requiredMode = REQUIRED) int number,
            @Schema(requiredMode = REQUIRED) String reference,
            @Schema(requiredMode = REQUIRED) long amount,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"OPEN", "SUCCEEDED", "FAILED"})
            String status,

            @Schema(requiredMode = REQUIRED, description = "Faux seulement si Jèko n'a sûrement rien reçu")
            boolean maybeSent,

            @Schema(nullable = true) String providerTransferId,
            @Schema(nullable = true) String errorCode,
            @Schema(requiredMode = REQUIRED) Instant createdAt) {}

    record AdminPayout(
            @Schema(requiredMode = REQUIRED) UUID id,
            @Schema(requiredMode = REQUIRED) UUID shopId,
            @Schema(nullable = true) String shopName,
            @Schema(requiredMode = REQUIRED) UUID paymentId,
            @Schema(requiredMode = REQUIRED) String orderNumber,
            @Schema(requiredMode = REQUIRED) long amount,
            @Schema(requiredMode = REQUIRED) String currency,
            @Schema(requiredMode = REQUIRED) PayoutStatus status,
            @Schema(nullable = true) BlockedReason blockedReason,
            @Schema(requiredMode = REQUIRED) int attemptCount,

            @Schema(nullable = true, description = "Référence du dernier essai")
            String reference,

            @Schema(nullable = true) String providerTransferId,
            @Schema(requiredMode = REQUIRED) Instant createdAt,
            @Schema(nullable = true) Instant paidAt) {}

    record AdminPayoutPage(
            @Schema(requiredMode = REQUIRED) List<AdminPayout> items,
            @Schema(requiredMode = REQUIRED) boolean hasMore,
            @Schema(requiredMode = REQUIRED) int limit,
            @Schema(requiredMode = REQUIRED) int offset) {}

    record AdminRefund(
            @Schema(requiredMode = REQUIRED) UUID id,
            @Schema(requiredMode = REQUIRED) UUID shopId,
            @Schema(nullable = true) String shopName,
            @Schema(requiredMode = REQUIRED) UUID paymentId,
            @Schema(requiredMode = REQUIRED) String orderNumber,
            @Schema(requiredMode = REQUIRED) long amount,
            @Schema(requiredMode = REQUIRED) String currency,
            @Schema(requiredMode = REQUIRED) RefundMode mode,
            @Schema(requiredMode = REQUIRED) RefundCause cause,
            @Schema(requiredMode = REQUIRED) RefundStatus status,
            @Schema(nullable = true) RefundBlockedReason blockedReason,
            @Schema(requiredMode = REQUIRED) int attemptCount,

            @Schema(nullable = true, description = "Référence du transfert ouvert")
            String reference,

            @Schema(nullable = true) String providerTransferId,
            @Schema(nullable = true) LocalDate declaredOn,
            @Schema(requiredMode = REQUIRED) Instant createdAt,
            @Schema(nullable = true) Instant completedAt) {}

    record AdminRefundPage(
            @Schema(requiredMode = REQUIRED) List<AdminRefund> items,
            @Schema(requiredMode = REQUIRED) boolean hasMore,
            @Schema(requiredMode = REQUIRED) int limit,
            @Schema(requiredMode = REQUIRED) int offset) {}

    record AdminPlatformPayout(
            @Schema(requiredMode = REQUIRED) UUID id,
            @Schema(requiredMode = REQUIRED) String country,
            @Schema(requiredMode = REQUIRED) LocalDate businessDay,
            @Schema(requiredMode = REQUIRED) int chunk,
            @Schema(requiredMode = REQUIRED) long amount,
            @Schema(requiredMode = REQUIRED) String currency,
            @Schema(requiredMode = REQUIRED) PlatformPayoutStatus status,
            @Schema(nullable = true) PlatformBlockedReason blockedReason,
            @Schema(requiredMode = REQUIRED) int attemptCount,

            @Schema(nullable = true, description = "Référence du dernier essai")
            String reference,

            @Schema(nullable = true) String providerTransferId,
            @Schema(requiredMode = REQUIRED) Instant createdAt,
            @Schema(nullable = true) Instant paidAt) {}

    record AdminPlatformPayoutPage(
            @Schema(requiredMode = REQUIRED) List<AdminPlatformPayout> items,
            @Schema(requiredMode = REQUIRED) boolean hasMore,
            @Schema(requiredMode = REQUIRED) int limit,
            @Schema(requiredMode = REQUIRED) int offset) {}

    record AdminPayoutDetail(
            @Schema(requiredMode = REQUIRED) AdminPayout payout,
            @Schema(requiredMode = REQUIRED) List<AdminTransferAttempt> attempts) {}

    record AdminTransactionDetail(
            @Schema(requiredMode = REQUIRED) AdminPayment payment,
            @Schema(requiredMode = REQUIRED) List<AdminJournalEntry> journal,
            @Schema(nullable = true) AdminPayoutDetail payout,
            @Schema(nullable = true) AdminRefund refund) {}
}
