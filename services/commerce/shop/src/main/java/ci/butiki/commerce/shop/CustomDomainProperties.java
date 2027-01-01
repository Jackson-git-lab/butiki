package ci.butiki.commerce.shop;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param addresses adresses IP des serveurs, acceptées pour un domaine nu (A, AAAA) ; vide : celles de la cible
 *     {@code boutiques.<domaine>}
 * @param resolvers résolveurs DNS interrogés
 * @param timeout délai d'une question DNS
 * @param recheckAfter un domaine est recontrôlé après ce délai
 */
@ConfigurationProperties("butiki.domains")
record CustomDomainProperties(
        @DefaultValue List<String> addresses,
        @DefaultValue({"1.1.1.1", "8.8.8.8"}) List<String> resolvers,
        @DefaultValue("2s") Duration timeout,
        @DefaultValue("24h") Duration recheckAfter) {}
