package ci.butiki.commerce.shop;

import java.time.Instant;
import java.util.List;

/** Toutes les publicités d'une boutique : bannières puis emplacements, chacun dans son ordre. */
public record AdsResponse(List<AdResponse> ads, List<String> ticker, Instant flashSaleEndsAt) {}
