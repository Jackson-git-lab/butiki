package ci.butiki.identity.web;

import ci.butiki.identity.mfa.MfaService;
import ci.butiki.identity.privacy.AccountExports;
import ci.butiki.identity.privacy.ExportGate;
import ci.butiki.security.RecentAuth;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Données personnelles")
class MeExportController {

    private final AccountExports exports;
    private final ExportGate gate;
    private final MfaService mfa;

    MeExportController(AccountExports exports, ExportGate gate, MfaService mfa) {
        this.exports = exports;
        this.gate = gate;
        this.mfa = mfa;
    }

    @GetMapping("/me/export")
    @PreAuthorize("hasRole('CUSTOMER')")
    @RecentAuth
    @Operation(
            summary = "Exporter les données de mon compte",
            description = "Compte, appareils, consentements, boutiques et journal de sécurité. Authentification de"
                    + " moins de 10 minutes, avec le second facteur s'il est activé. 5 exports par jour ; le titulaire"
                    + " est prévenu.")
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "auth.reauthentication-required ou mfa.required")
    @ApiResponse(responseCode = "429", description = "privacy.export-limit (retryAfterSeconds)")
    ResponseEntity<AccountExports.Export> export(@AuthenticationPrincipal Jwt jwt) {
        UUID accountId = UUID.fromString(jwt.getSubject());
        mfa.requireVerified(accountId, jwt.getClaimAsStringList("amr"));
        gate.open(accountId, ExportGate.Part.ACCOUNT);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(exports.of(accountId));
    }
}
