package ci.butiki.identity.web;

import ci.butiki.identity.privacy.AccountDeletions;
import ci.butiki.identity.privacy.AccountExports;
import io.swagger.v3.oas.annotations.Hidden;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sujet d'une suppression en cours, pour Commerce. La tâche est différée : il n'y a pas de jeton d'utilisateur à
 * retransmettre. Le secret entre services est exigé, la demande doit être en cours d'exécution, et la passerelle ne
 * route pas {@code /internal/**}.
 */
@RestController
@Hidden
class InternalErasureController {

    private final AccountDeletions deletions;
    private final byte[] internalToken;

    InternalErasureController(AccountDeletions deletions, @Value("${butiki.internal.token}") String internalToken) {
        this.deletions = deletions;
        this.internalToken = internalToken.getBytes(StandardCharsets.UTF_8);
    }

    @GetMapping("/internal/privacy/requests/{requestId}/subject")
    ResponseEntity<AccountExports.Subject> subject(
            @PathVariable UUID requestId,
            @RequestHeader(name = InternalShopController.TOKEN_HEADER, required = false) String token) {
        // Comparaison en temps constant : la durée de la réponse ne dit rien du secret.
        if (token == null || !MessageDigest.isEqual(internalToken, token.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return deletions
                .subjectOf(requestId)
                .map(subject ->
                        ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(subject))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
