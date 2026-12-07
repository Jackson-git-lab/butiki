package ci.butiki.identity.web;

import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Tag(name = "Session")
class MeController {

    /** Le compte connecté, et ce que son jeton lui permet : les applications front s'en servent au démarrage. */
    record Me(
            UUID accountId,
            String phone,
            String email,
            String displayName,
            String locale,
            List<String> roles,
            UUID shopId) {}

    private final AccountRepository accounts;

    MeController(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            summary = "Compte connecté",
            description = "401 sans jeton valable : le front tente alors /auth/refresh.")
    Me me(@AuthenticationPrincipal Jwt jwt) {
        Account account = accounts.findById(UUID.fromString(jwt.getSubject()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String shopId = jwt.getClaimAsString("shop_id");
        return new Me(
                account.id(),
                account.phone().orElse(null),
                account.email().orElse(null),
                account.displayName().orElse(null),
                account.locale(),
                jwt.getClaimAsStringList("roles"),
                shopId == null ? null : UUID.fromString(shopId));
    }
}
