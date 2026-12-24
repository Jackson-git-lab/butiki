package ci.butiki.identity.web;

import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.mfa.MfaService;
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
            UUID shopId,
            List<String> shopPermissions,
            boolean mfaEnabled,
            boolean mfaRequired,
            boolean staff) {}

    private final AccountRepository accounts;
    private final MfaService mfa;

    MeController(AccountRepository accounts, MfaService mfa) {
        this.accounts = accounts;
        this.mfa = mfa;
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            summary = "Compte connecté",
            description =
                    "401 sans jeton valable : le front tente alors /auth/refresh. mfaRequired : la validation en deux"
                            + " étapes est active et cette session doit encore saisir son code (POST /auth/2fa/verify). staff : compte de"
                            + " l'équipe Butiki, même avant l'activation de la validation en deux étapes ; toujours faux"
                            + " tant que mfaRequired est vrai.")
    Me me(@AuthenticationPrincipal Jwt jwt) {
        Account account = accounts.findById(UUID.fromString(jwt.getSubject()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String shopId = jwt.getClaimAsString("shop_id");
        List<String> permissions = jwt.getClaimAsStringList("shop_permissions");
        boolean mfaEnabled = mfa.isEnabled(account.id());
        List<String> amr = jwt.getClaimAsStringList("amr");
        // Vrai tant que la session n'a pas saisi le second facteur : elle n'a alors que les droits d'un acheteur.
        boolean mfaRequired = mfaEnabled && (amr == null || !amr.contains("mfa"));
        return new Me(
                account.id(),
                account.phone().orElse(null),
                account.email().orElse(null),
                account.displayName().orElse(null),
                account.locale(),
                jwt.getClaimAsStringList("roles"),
                shopId == null ? null : UUID.fromString(shopId),
                permissions == null ? List.of() : permissions,
                mfaEnabled,
                mfaRequired,
                // Les rôles d'équipe ne sont dans le jeton qu'après le second facteur : sans ce champ, la console ne
                // saurait pas à qui proposer l'activation. Rien n'est révélé tant que le code reste à saisir.
                !mfaRequired && account.platformRole().isPresent());
    }
}
