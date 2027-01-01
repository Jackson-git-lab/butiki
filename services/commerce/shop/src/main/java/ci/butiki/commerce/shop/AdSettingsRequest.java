package ci.butiki.commerce.shop;

import java.time.Instant;
import java.util.List;

/**
 * @param ticker messages du bandeau, dans l'ordre ; liste vide : pas de bandeau
 * @param flashSaleEndsAt fin de la vente flash, à venir ; absente : pas de vente flash
 */
public record AdSettingsRequest(List<String> ticker, Instant flashSaleEndsAt) {}
