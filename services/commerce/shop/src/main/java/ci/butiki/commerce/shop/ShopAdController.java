package ci.butiki.commerce.shop;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.net.URI;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Publicités de la boutique : réservées au propriétaire, comme le reste de l'apparence (ADR 0027). */
@RestController
@RequestMapping("/shops/{shopId}/ads")
@Tag(name = "Publicités")
class ShopAdController {

    /** « 3 », « "3" » ou « W/"3" » : la version de la publicité, avec ou sans guillemets. */
    private static final Pattern VERSION = Pattern.compile("^(?:W/)?\"?(\\d{1,18})\"?$");

    private final ShopAds ads;

    ShopAdController(ShopAds ads) {
        this.ads = ads;
    }

    @GetMapping
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(summary = "Lister les publicités", description = "Bannières, emplacements, bandeau et vente flash.")
    AdsResponse listShopAds(@PathVariable UUID shopId) {
        return ads.list();
    }

    @PostMapping
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(
            summary = "Ajouter une publicité",
            description = "En dernière place. 5 bannières et 4 emplacements au plus. L'image est un média prêt de la"
                    + " boutique ; la cible est une page de la boutique, jamais une adresse libre.")
    @ApiResponse(responseCode = "201", description = "Publicité ajoutée")
    @ApiResponse(responseCode = "400", description = "ad.invalid (champs dans fields)")
    @ApiResponse(responseCode = "409", description = "ad.limit-reached ou shop.closed")
    ResponseEntity<AdResponse> createShopAd(@PathVariable UUID shopId, @RequestBody AdRequest body) {
        AdResponse created = ads.create(body);
        return ResponseEntity.created(URI.create("/shops/" + shopId + "/ads/" + created.id()))
                .eTag("\"" + created.version() + "\"")
                .body(created);
    }

    @PutMapping("/{adId}")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(
            summary = "Modifier une publicité",
            description = "Remplace ses réglages. If-Match porte la version lue.")
    @ApiResponse(responseCode = "400", description = "ad.invalid (champs dans fields, dont If-Match absent)")
    @ApiResponse(responseCode = "404", description = "ad.not-found")
    @ApiResponse(responseCode = "409", description = "ad.conflict ou shop.closed")
    ResponseEntity<AdResponse> updateShopAd(
            @PathVariable UUID shopId,
            @PathVariable UUID adId,
            @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @RequestBody AdRequest body) {
        AdResponse updated = ads.update(adId, body, version(ifMatch));
        return ResponseEntity.ok().eTag("\"" + updated.version() + "\"").body(updated);
    }

    @DeleteMapping("/{adId}")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(summary = "Supprimer une publicité", description = "L'image reste parmi les médias de la boutique.")
    @ApiResponse(responseCode = "204", description = "Publicité supprimée")
    @ApiResponse(responseCode = "404", description = "ad.not-found")
    ResponseEntity<Void> deleteShopAd(@PathVariable UUID shopId, @PathVariable UUID adId) {
        ads.delete(adId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/order")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(
            summary = "Changer l'ordre",
            description = "Tous les identifiants des bannières, ou des emplacements, dans le nouvel ordre.")
    @ApiResponse(responseCode = "409", description = "ad.conflict : la liste a changé entre-temps")
    AdsResponse reorderShopAds(@PathVariable UUID shopId, @RequestBody AdOrderRequest body) {
        return ads.reorder(body);
    }

    @PutMapping("/settings")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(
            summary = "Bandeau et vente flash",
            description = "Remplace les deux. 5 messages de 70 caractères au plus ; la fin de la vente flash est à"
                    + " venir, un an au plus.")
    @ApiResponse(responseCode = "400", description = "ad.invalid (champs dans fields)")
    AdsResponse changeShopAdSettings(@PathVariable UUID shopId, @RequestBody AdSettingsRequest body) {
        return ads.changeSettings(body);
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
