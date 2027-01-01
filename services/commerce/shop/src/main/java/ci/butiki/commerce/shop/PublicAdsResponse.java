package ci.butiki.commerce.shop;

import java.time.Instant;
import java.util.List;

/**
 * @param slides bannières affichées, dans l'ordre
 * @param tiles emplacements affichés, dans l'ordre
 * @param flashSaleEndsAt fin de la vente flash en cours, ou absente
 * @param timeZone fuseau du pays de la boutique, pour écrire les dates
 */
public record PublicAdsResponse(
        List<PublicAd> slides, List<PublicAd> tiles, List<String> ticker, Instant flashSaleEndsAt, String timeZone) {}
