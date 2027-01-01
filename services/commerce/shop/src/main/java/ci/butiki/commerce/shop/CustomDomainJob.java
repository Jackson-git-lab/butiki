package ci.butiki.commerce.shop;

import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Recontrôle chaque jour les domaines : un domaine abandonné puis repris par un tiers ne porte plus notre
 * enregistrement TXT. Le passage est fréquent mais ne traite que les domaines à recontrôler.
 */
@Component
class CustomDomainJob {

    private static final Logger LOG = LoggerFactory.getLogger(CustomDomainJob.class);

    private final CustomDomains domains;
    private final CustomDomainProperties properties;
    private final Clock clock;

    CustomDomainJob(CustomDomains domains, CustomDomainProperties properties, Clock clock) {
        this.domains = domains;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(
            fixedDelayString = "${butiki.domains.check-interval:1h}",
            initialDelayString = "${butiki.domains.check-interval:1h}")
    void run() {
        for (var key : domains.dueForCheck(clock.instant().minus(properties.recheckAfter()))) {
            try {
                if (!domains.closed(key.shopId())) {
                    domains.recheck(key.shopId(), key.id());
                }
            } catch (RuntimeException e) {
                // Un domaine en échec ne bloque pas les autres ; il sera repris au prochain passage.
                LOG.warn("Domaine {} de la boutique {} non contrôlé : {}", key.id(), key.shopId(), e.toString());
            }
        }
    }
}
