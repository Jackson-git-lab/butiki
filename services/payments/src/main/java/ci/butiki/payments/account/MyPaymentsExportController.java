package ci.butiki.payments.account;

import ci.butiki.security.RecentAuth;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** La part de Paiements dans l'export des données d'une personne : les comptes de ses boutiques, numéros masqués. */
@RestController
@Tag(name = "Données personnelles")
class MyPaymentsExportController {

    @Schema(name = "ExportedPaymentAccount")
    record Account(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID shopId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String country,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String businessName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String status,

            /* Absent trois ans après la fermeture du compte. */
            String payoutNumberMasked,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<MerchantAccountStore.Change> history) {}

    @Schema(name = "PaymentsExport")
    record Export(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant exportedAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Account> accounts) {}

    private final SubjectLookup subjects;
    private final MerchantAccountStore store;
    private final Clock clock;

    MyPaymentsExportController(SubjectLookup subjects, MerchantAccountStore store, Clock clock) {
        this.subjects = subjects;
        this.store = store;
        this.clock = clock;
    }

    @GetMapping("/payments/mine/export")
    @PreAuthorize("hasRole('CUSTOMER')")
    @RecentAuth
    @Operation(
            summary = "Exporter les comptes de paiement de mes boutiques",
            description = "Comptes des boutiques possédées, numéros masqués. Authentification de moins de 10 minutes,"
                    + " avec le second facteur s'il est activé ; 5 exports par jour.")
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "auth.reauthentication-required ou mfa.required")
    @ApiResponse(responseCode = "429", description = "privacy.export-limit (retryAfterSeconds)")
    @ApiResponse(responseCode = "503", description = "privacy.unavailable")
    ResponseEntity<Export> export(@AuthenticationPrincipal Jwt jwt) {
        List<Account> accounts = subjects.current(jwt.getTokenValue()).ownedShopIds().stream()
                .map(this::account)
                .flatMap(Optional::stream)
                .toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Export(clock.instant(), accounts));
    }

    private Optional<Account> account(UUID shopId) {
        return store.find(shopId)
                .map(a -> new Account(
                        a.shopId,
                        a.country,
                        a.businessName,
                        a.status.name(),
                        a.payoutNumberMasked,
                        store.history(shopId)));
    }
}
