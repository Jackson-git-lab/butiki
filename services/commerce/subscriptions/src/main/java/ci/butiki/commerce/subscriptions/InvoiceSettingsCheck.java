package ci.butiki.commerce.subscriptions;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/** Refuse de démarrer en production tant que les mentions légales du vendeur ne sont pas toutes renseignées. */
class InvoiceSettingsCheck implements InitializingBean {

    private final InvoiceProperties properties;
    private final Environment environment;

    InvoiceSettingsCheck(InvoiceProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        if (environment.acceptsProfiles(Profiles.of("prod"))
                && !properties.seller().complete()) {
            throw new IllegalStateException("butiki.invoices.seller : société, adresse, RCCM, NCC et mention de TVA"
                    + " sont obligatoires en production (valeur actuelle « " + InvoiceProperties.TO_COMPLETE
                    + " » refusée)");
        }
    }
}
