package ci.butiki.payments.admin;

import ci.butiki.payments.account.AccountStatus;
import ci.butiki.payments.admin.AdminViews.AdminAccountPage;
import ci.butiki.payments.admin.AdminViews.AdminPayoutPage;
import ci.butiki.payments.admin.AdminViews.AdminPlatformPayoutPage;
import ci.butiki.payments.admin.AdminViews.AdminRefundPage;
import ci.butiki.payments.admin.AdminViews.AdminSummary;
import ci.butiki.payments.admin.AdminViews.AdminTransactionDetail;
import ci.butiki.payments.admin.AdminViews.AdminTransactionPage;
import ci.butiki.payments.payment.PaymentStatus;
import ci.butiki.payments.payment.Purpose;
import ci.butiki.payments.payout.BlockedReason;
import ci.butiki.payments.payout.PayoutStatus;
import ci.butiki.payments.platformpayout.PlatformPayoutStatus;
import ci.butiki.payments.refund.RefundBlockedReason;
import ci.butiki.payments.refund.RefundStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Consultation des paiements par l'équipe Butiki, en lecture seule. Joignable seulement depuis les adresses autorisées
 * de la passerelle ; le service revérifie le rôle et la validation en deux étapes du jeton (ADR 0025).
 */
@RestController
@Tag(name = "Administration des paiements")
@RequestMapping("/admin/payments")
@PreAuthorize("@platformAccess.staff()")
@ApiResponse(responseCode = "403", description = "auth.forbidden")
class AdminPaymentController {

    static final int MAX_PAGE = 100;
    /** Période lue quand la liste des paiements n'est limitée ni à une boutique ni à une commande. */
    static final Duration DEFAULT_PERIOD = Duration.ofDays(30);

    static final Duration MAX_PERIOD = Duration.ofDays(90);

    private static final Pattern COUNTRY = Pattern.compile("[A-Z]{2}");

    private final AdminPayments payments;
    private final Clock clock;

    AdminPaymentController(AdminPayments payments, Clock clock) {
        this.payments = payments;
        this.clock = clock;
    }

    @GetMapping("/summary")
    @Operation(
            summary = "Voir ce qui attend l'équipe",
            description = "SUPPORT ou ADMIN. Compté au moment de l'appel : transferts bloqués par cause ou sans"
                    + " résultat, montants divergents, paiements ni reversés ni remboursés.")
    ResponseEntity<AdminSummary> summary() {
        return noStore(payments.summary());
    }

    @GetMapping("/accounts")
    @Operation(
            summary = "Lister les comptes de paiement",
            description = "SUPPORT ou ADMIN. Du plus récemment changé au plus ancien, avec le statut de la vérification"
                    + " chez Jèko. Aucune donnée d'identité.")
    ResponseEntity<AdminAccountPage> accounts(
            @RequestParam(required = false) AccountStatus status,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        return noStore(payments.accounts(status, pageSize(limit), Math.max(offset, 0)));
    }

    @GetMapping("/transactions")
    @Operation(
            summary = "Lister les paiements",
            description = "SUPPORT ou ADMIN. Du plus récent au plus ancien, from inclus et to exclu. Sans shopId ni"
                    + " orderNumber, les 30 derniers jours, 90 au plus ; les montants divergents (status"
                    + " AMOUNT_MISMATCH) sont listés quelle que soit leur date.")
    @ApiResponse(responseCode = "400", description = "payment.invalid-filter")
    ResponseEntity<AdminTransactionPage> transactions(
            @RequestParam(required = false) UUID shopId,
            @RequestParam(required = false) String orderNumber,
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(required = false) Purpose purpose,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        String number = orderNumber == null || orderNumber.isBlank() ? null : orderNumber.strip();
        if (from != null && to != null && from.isAfter(to)) {
            throw new AdminPaymentErrors.InvalidFilterException();
        }
        Instant since = from;
        // Un montant divergent reste à traiter tant qu'il existe : la liste ne doit pas le perdre avec le temps.
        if (shopId == null && number == null && status != PaymentStatus.AMOUNT_MISMATCH) {
            Instant end = to == null ? clock.instant() : to;
            if (since == null) {
                since = end.minus(DEFAULT_PERIOD);
            } else if (Duration.between(since, end).compareTo(MAX_PERIOD) > 0) {
                throw new AdminPaymentErrors.InvalidFilterException();
            }
        }
        return noStore(payments.transactions(
                shopId, number, status, purpose, since, to, pageSize(limit), Math.max(offset, 0)));
    }

    @GetMapping("/shops/{shopId}/transactions/{id}")
    @Operation(
            summary = "Voir un paiement",
            description = "SUPPORT ou ADMIN. Le paiement, son journal, son reversement avec ses essais et son"
                    + " remboursement. Le numéro du payeur est masqué.")
    @ApiResponse(responseCode = "404", description = "payment.not-found")
    ResponseEntity<AdminTransactionDetail> transaction(@PathVariable UUID shopId, @PathVariable UUID id) {
        return noStore(payments.detail(shopId, id).orElseThrow(AdminPaymentErrors.NotFoundException::new));
    }

    @GetMapping("/payouts")
    @Operation(summary = "Lister les reversements", description = "SUPPORT ou ADMIN. Du plus récent au plus ancien.")
    @ApiResponse(responseCode = "400", description = "payment.invalid-filter")
    ResponseEntity<AdminPayoutPage> payouts(
            @RequestParam(required = false) UUID shopId,
            @RequestParam(required = false) PayoutStatus status,
            @RequestParam(required = false) BlockedReason blockedReason,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        return noStore(payments.payouts(shopId, status, blockedReason, pageSize(limit), Math.max(offset, 0)));
    }

    @GetMapping("/refunds")
    @Operation(summary = "Lister les remboursements", description = "SUPPORT ou ADMIN. Du plus récent au plus ancien.")
    @ApiResponse(responseCode = "400", description = "payment.invalid-filter")
    ResponseEntity<AdminRefundPage> refunds(
            @RequestParam(required = false) UUID shopId,
            @RequestParam(required = false) RefundStatus status,
            @RequestParam(required = false) RefundBlockedReason blockedReason,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        return noStore(payments.refunds(shopId, status, blockedReason, pageSize(limit), Math.max(offset, 0)));
    }

    @GetMapping("/platform-payouts")
    @Operation(
            summary = "Lister les virements vers Butiki",
            description = "SUPPORT ou ADMIN. Du plus récent au plus ancien.")
    @ApiResponse(responseCode = "400", description = "payment.invalid-filter")
    ResponseEntity<AdminPlatformPayoutPage> platformPayouts(
            @RequestParam(required = false) String country,
            @RequestParam(required = false) PlatformPayoutStatus status,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        if (country != null && !COUNTRY.matcher(country).matches()) {
            throw new AdminPaymentErrors.InvalidFilterException();
        }
        return noStore(payments.platformPayouts(country, status, pageSize(limit), Math.max(offset, 0)));
    }

    private static int pageSize(int limit) {
        return Math.clamp(limit, 1, MAX_PAGE);
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
