package ci.butiki.identity.web;

import ci.butiki.identity.mfa.MfaService;
import ci.butiki.identity.privacy.AccountExports;
import ci.butiki.identity.privacy.ExportGate;
import ci.butiki.security.RecentAuth;
import io.swagger.v3.oas.annotations.Hidden;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contacts vérifiés et boutiques possédées, pour que Commerce et Paiements composent leur part d'un export. Comme
 * {@link InternalShopController} : secret entre services et jeton de l'utilisateur. Les règles de l'export
 * (authentification récente, second facteur, limite quotidienne, avis) s'appliquent aussi ici : aucune partie ne
 * sort sans elles.
 */
@RestController
@Hidden
class InternalSubjectController {

    private final AccountExports exports;
    private final ExportGate gate;
    private final MfaService mfa;
    private final byte[] internalToken;

    InternalSubjectController(
            AccountExports exports,
            ExportGate gate,
            MfaService mfa,
            @Value("${butiki.internal.token}") String internalToken) {
        this.exports = exports;
        this.gate = gate;
        this.mfa = mfa;
        this.internalToken = internalToken.getBytes(StandardCharsets.UTF_8);
    }

    @GetMapping("/internal/me/subject")
    @PreAuthorize("hasRole('CUSTOMER')")
    @RecentAuth
    ResponseEntity<AccountExports.Subject> subject(
            @RequestParam ExportGate.Part part,
            @RequestHeader(name = InternalShopController.TOKEN_HEADER, required = false) String token,
            @AuthenticationPrincipal Jwt jwt) {
        // Comparaison en temps constant : la durée de la réponse ne dit rien du secret.
        if (token == null || !MessageDigest.isEqual(internalToken, token.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        UUID accountId = UUID.fromString(jwt.getSubject());
        mfa.requireVerified(accountId, jwt.getClaimAsStringList("amr"));
        gate.open(accountId, part);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(exports.subject(accountId));
    }
}
