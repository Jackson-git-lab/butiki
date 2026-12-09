package ci.butiki.commerce.shop;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param identityUrl adresse interne du service Identité
 * @param internalToken secret partagé des appels entre services, le même que {@code butiki.internal.token}
 *     d'Identité
 */
@ConfigurationProperties("butiki.shop")
record ShopProperties(String identityUrl, String internalToken) {}
