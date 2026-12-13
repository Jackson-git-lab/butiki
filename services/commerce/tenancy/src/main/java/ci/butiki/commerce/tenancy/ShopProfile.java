package ci.butiki.commerce.tenancy;

/**
 * Ce que les autres modules publient sur une boutique.
 *
 * @param contactPhone téléphone du commerçant (informations légales), format E.164 ; null tant qu'il n'est pas saisi
 * @param contactEmail e-mail du commerçant (informations légales) ; null tant qu'il n'est pas saisi
 */
public record ShopProfile(String name, String slug, Country country, String contactPhone, String contactEmail) {}
