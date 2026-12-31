package ci.butiki.commerce.shop;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param identityUrl adresse interne du service Identité
 * @param internalToken secret partagé des appels entre services, le même que {@code butiki.internal.token}
 *     d'Identité
 * @param rootDomain domaine de la plateforme : une boutique est servie sur {@code <adresse>.<domaine>}
 */
@ConfigurationProperties("butiki.shop")
record ShopProperties(
        String identityUrl,
        String internalToken,
        @DefaultValue("butiki.ci") String rootDomain) {}
