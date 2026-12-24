package ci.butiki.identity.web;

import ci.butiki.identity.account.Role;
import ci.butiki.identity.account.ShopMembership;
import ci.butiki.identity.account.ShopMembershipRepository;
import ci.butiki.identity.account.StaffProfile;
import ci.butiki.identity.mfa.MfaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Session")
class MeShopsController {

    /** Une boutique du compte ; {@code shopName} peut manquer, {@code profile} ne vaut que pour un employé. */
    record MyShop(UUID shopId, String shopName, Role role, StaffProfile profile) {}

    private final ShopMembershipRepository memberships;
    private final MfaService mfa;

    MeShopsController(ShopMembershipRepository memberships, MfaService mfa) {
        this.memberships = memberships;
        this.mfa = mfa;
    }

    @GetMapping("/me/shops")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            summary = "Mes boutiques",
            description = "Celle dont on est propriétaire d'abord. Vide tant que la validation en deux étapes n'est"
                    + " pas saisie. POST /auth/shop passe de l'une à l'autre.")
    List<MyShop> shops(@AuthenticationPrincipal Jwt jwt) {
        UUID accountId = UUID.fromString(jwt.getSubject());
        List<String> amr = jwt.getClaimAsStringList("amr");
        if ((amr == null || !amr.contains("mfa")) && mfa.isEnabled(accountId)) {
            return List.of();
        }
        return memberships.findByIdAccountId(accountId).stream()
                .sorted(Comparator.comparing((ShopMembership m) -> m.role() != Role.SHOP_OWNER)
                        .thenComparing(ShopMembership::createdAt))
                .map(m -> new MyShop(
                        m.shopId(),
                        m.shopName().orElse(null),
                        m.role(),
                        m.staffProfile().orElse(null)))
                .toList();
    }
}
