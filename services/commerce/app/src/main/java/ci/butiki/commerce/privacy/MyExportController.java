package ci.butiki.commerce.privacy;

import ci.butiki.commerce.orders.SubjectData;
import ci.butiki.commerce.shop.OwnedShops;
import ci.butiki.commerce.subscriptions.OwnedSubscriptions;
import ci.butiki.security.RecentAuth;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** La part de Commerce dans l'export des données d'une personne. */
@RestController
@Tag(name = "Données personnelles")
class MyExportController {

    @Schema(name = "ExportedShop")
    record Shop(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            OwnedShops.Profile profile,

            OwnedSubscriptions.Plan subscription,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<OwnedSubscriptions.Invoice> invoices) {}

    @Schema(name = "CommerceExport")
    record Export(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant exportedAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<SubjectData.CustomerFile> customerFiles,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<SubjectData.SubjectOrder> orders,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<SubjectData.BlockedNumber> blockedPhones,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Shop> ownedShops) {}

    private final SubjectLookup subjects;
    private final SubjectData data;
    private final OwnedShops shops;
    private final OwnedSubscriptions subscriptions;
    private final Clock clock;

    MyExportController(
            SubjectLookup subjects, SubjectData data, OwnedShops shops, OwnedSubscriptions subscriptions, Clock clock) {
        this.subjects = subjects;
        this.data = data;
        this.shops = shops;
        this.subscriptions = subscriptions;
        this.clock = clock;
    }

    @GetMapping("/orders/mine/export")
    @PreAuthorize("hasRole('CUSTOMER')")
    @RecentAuth
    @Operation(
            summary = "Exporter mes commandes et mes boutiques",
            description = "Commandes passées par le compte ou avec ses contacts vérifiés, fiches clients à ces"
                    + " contacts, boutiques possédées avec abonnement et factures, boutiques qui ont bloqué son numéro."
                    + " Une commande trouvée par son seul"
                    + " numéro sort sans nom ni adresse. Authentification de moins de 10 minutes, avec le second"
                    + " facteur s'il est activé ; 5 exports par jour.")
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "auth.reauthentication-required ou mfa.required")
    @ApiResponse(responseCode = "429", description = "privacy.export-limit (retryAfterSeconds)")
    @ApiResponse(responseCode = "503", description = "privacy.unavailable")
    ResponseEntity<Export> export(@AuthenticationPrincipal Jwt jwt) {
        UUID accountId = UUID.fromString(jwt.getSubject());
        SubjectLookup.Subject subject = subjects.current(jwt.getTokenValue());
        SubjectData.Found found = data.of(accountId, subject.phone(), subject.email());
        List<Shop> owned = subject.ownedShopIds().stream()
                .map(shopId -> shops.of(shopId, accountId)
                        .map(profile -> new Shop(
                                profile, subscriptions.planOf(shopId).orElse(null), subscriptions.invoicesOf(shopId)))
                        .orElse(null))
                .filter(Objects::nonNull)
                .toList();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new Export(clock.instant(), found.customerFiles(), found.orders(), found.blockedPhones(), owned));
    }
}
