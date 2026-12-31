package ci.butiki.commerce.shop;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Fermeture d'une boutique ({@code butiki.privacy.*}).
 *
 * @param closedShopRetention délai après la fermeture avant l'effacement ; la réouverture est possible jusque-là
 * @param purgeNotice préavis de l'effacement envoyé au propriétaire
 * @param announcementInterval délai avant de republier la fermeture tant que Paiements n'a pas confirmé
 */
@ConfigurationProperties("butiki.privacy")
record ClosureProperties(
        @DefaultValue("30d") Duration closedShopRetention,
        @DefaultValue("7d") Duration purgeNotice,
        @DefaultValue("1d") Duration announcementInterval) {

    ClosureProperties {
        if (closedShopRetention.isNegative()
                || closedShopRetention.isZero()
                || purgeNotice.isNegative()
                || purgeNotice.compareTo(closedShopRetention) > 0
                || announcementInterval.isNegative()
                || announcementInterval.isZero()) {
            throw new IllegalStateException("butiki.privacy : durées de fermeture de boutique incohérentes");
        }
    }
}
