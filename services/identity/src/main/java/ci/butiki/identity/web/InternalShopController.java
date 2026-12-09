package ci.butiki.identity.web;

import ci.butiki.identity.account.ShopOwnership;
import io.swagger.v3.oas.annotations.Hidden;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Appels des autres services, jamais du navigateur : la passerelle ne route pas {@code /internal/**}.
 *
 * <p>Deux preuves sont exigées : le secret partagé entre services ({@code X-Internal-Token}), et le jeton de
 * l'utilisateur, retransmis par l'appelant. Le compte vient du jeton, pas d'un paramètre : un service ne peut
 * rien faire au nom d'un compte qui ne l'a pas demandé.
 */
@RestController
@Hidden
class InternalShopController {

    static final String TOKEN_HEADER = "X-Internal-Token";

    private final ShopOwnership ownership;
    private final byte[] internalToken;

    InternalShopController(ShopOwnership ownership, @Value("${butiki.internal.token}") String internalToken) {
        this.ownership = ownership;
        this.internalToken = internalToken.getBytes(StandardCharsets.UTF_8);
    }

    /** Commerce vient de créer la boutique : son créateur en devient propriétaire. */
    @PutMapping("/internal/shops/{shopId}/owner")
    @PreAuthorize("hasRole('CUSTOMER')")
    ResponseEntity<Void> claimOwnership(
            @PathVariable UUID shopId,
            @RequestHeader(name = TOKEN_HEADER, required = false) String token,
            @AuthenticationPrincipal Jwt jwt) {
        // Comparaison en temps constant : la durée de la réponse ne dit rien du secret.
        if (token == null || !MessageDigest.isEqual(internalToken, token.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        ownership.claim(shopId, UUID.fromString(jwt.getSubject()));
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> refused(ShopOwnership.RefusedException e) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        switch (e.refusal()) {
            case ALREADY_OWNED -> {
                problem.setTitle("La boutique a déjà un propriétaire");
                problem.setProperty("code", "shop.already-owned");
            }
            case LIMIT_REACHED -> {
                problem.setTitle("Nombre maximal de boutiques atteint");
                problem.setProperty("code", "shop.limit-reached");
            }
        }
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
    }
}
