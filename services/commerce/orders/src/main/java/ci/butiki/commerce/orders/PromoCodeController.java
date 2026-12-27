package ci.butiki.commerce.orders;

import ci.butiki.security.StaffAccess;
import ci.butiki.security.StaffPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Codes promo de la boutique, pour le propriétaire et ses employés : l'accès à {@code /shops/{shopId}/…} est vérifié
 * avant d'arriver ici, et la boutique courante est posée.
 */
@StaffAccess(StaffPermission.PROMOTIONS)
@RestController
@RequestMapping("/shops/{shopId}/promo-codes")
@Tag(name = "Codes promo")
class PromoCodeController {

    /** « 3 », « "3" » ou « W/"3" » : la version du code, avec ou sans guillemets. */
    private static final Pattern VERSION = Pattern.compile("^(?:W/)?\"?(\\d{1,18})\"?$");

    private final PromoCodes promoCodes;

    PromoCodeController(PromoCodes promoCodes) {
        this.promoCodes = promoCodes;
    }

    @GetMapping
    @Operation(
            summary = "Lister les codes promo",
            description = "Les plus récents d'abord, avec leur nombre d'utilisations (usedCount). Le filtre status"
                    + " garde les codes ACTIVE (en cours), SCHEDULED (pas encore commencés), EXPIRED (fin passée) ou"
                    + " INACTIVE (désactivés).")
    @ApiResponse(responseCode = "400", description = "promo.invalid : statut inconnu")
    List<PromoCodeResponse> listPromoCodes(
            @PathVariable UUID shopId,
            @Parameter(description = "active, scheduled, expired ou inactive") @RequestParam(required = false)
                    String status) {
        return promoCodes.list(status);
    }

    @PostMapping
    @Operation(
            summary = "Créer un code promo",
            description = "La devise est celle de la boutique : elle n'est jamais lue dans la demande.")
    @ApiResponse(responseCode = "201", description = "Code créé")
    @ApiResponse(responseCode = "400", description = "promo.invalid (champs dans fields)")
    @ApiResponse(responseCode = "409", description = "promo.code-taken")
    ResponseEntity<PromoCodeResponse> createPromoCode(@PathVariable UUID shopId, @RequestBody PromoCodeRequest body) {
        PromoCodeResponse created = promoCodes.create(body);
        return ResponseEntity.created(URI.create("/shops/" + shopId + "/promo-codes/" + created.id()))
                .eTag("\"" + created.version() + "\"")
                .body(created);
    }

    @PutMapping("/{promoCodeId}")
    @Operation(
            summary = "Modifier un code promo",
            description = "Remplace les réglages. If-Match porte la version lue (version du code) : refusé si le code a"
                    + " changé depuis. Le code et sa nature ne changent plus une fois le code utilisé.")
    @ApiResponse(responseCode = "400", description = "promo.invalid (champs dans fields, dont If-Match absent)")
    @ApiResponse(responseCode = "404", description = "promo.not-found")
    @ApiResponse(responseCode = "409", description = "promo.conflict, promo.code-taken ou promo.in-use")
    ResponseEntity<PromoCodeResponse> updatePromoCode(
            @PathVariable UUID shopId,
            @PathVariable UUID promoCodeId,
            @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @RequestBody PromoCodeRequest body) {
        PromoCodeResponse updated = promoCodes.update(promoCodeId, body, version(ifMatch));
        return ResponseEntity.ok().eTag("\"" + updated.version() + "\"").body(updated);
    }

    @PostMapping("/{promoCodeId}/activate")
    @Operation(summary = "Activer un code promo", description = "Sans effet s'il est déjà actif.")
    @ApiResponse(responseCode = "404", description = "promo.not-found")
    PromoCodeResponse activatePromoCode(@PathVariable UUID shopId, @PathVariable UUID promoCodeId) {
        return promoCodes.setActive(promoCodeId, true);
    }

    @PostMapping("/{promoCodeId}/deactivate")
    @Operation(
            summary = "Désactiver un code promo",
            description = "Le code n'est plus accepté ; les commandes déjà passées gardent leur remise.")
    @ApiResponse(responseCode = "404", description = "promo.not-found")
    PromoCodeResponse deactivatePromoCode(@PathVariable UUID shopId, @PathVariable UUID promoCodeId) {
        return promoCodes.setActive(promoCodeId, false);
    }

    @DeleteMapping("/{promoCodeId}")
    @Operation(
            summary = "Supprimer un code promo",
            description = "Seulement s'il n'a jamais servi ; sinon le désactiver.")
    @ApiResponse(responseCode = "204", description = "Code supprimé")
    @ApiResponse(responseCode = "404", description = "promo.not-found")
    @ApiResponse(responseCode = "409", description = "promo.in-use : le code a déjà servi")
    ResponseEntity<Void> deletePromoCode(@PathVariable UUID shopId, @PathVariable UUID promoCodeId) {
        promoCodes.delete(promoCodeId);
        return ResponseEntity.noContent().build();
    }

    /** Version annoncée par {@code If-Match} ; null si l'en-tête est absent ou illisible (refusé par le service). */
    private static Long version(String ifMatch) {
        if (ifMatch == null) {
            return null;
        }
        Matcher matcher = VERSION.matcher(ifMatch.strip());
        return matcher.matches() ? Long.valueOf(matcher.group(1)) : null;
    }
}
