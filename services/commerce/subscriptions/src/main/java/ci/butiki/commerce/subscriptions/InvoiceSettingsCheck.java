package ci.butiki.commerce.subscriptions;

import org.springframework.beans.factory.InitializingBean;

/** Refuse de démarrer tant que les mentions légales du vendeur ne sont pas toutes renseignées. */
class InvoiceSettingsCheck implements InitializingBean {

    private final InvoiceProperties properties;

    InvoiceSettingsCheck(InvoiceProperties properties) {
        this.properties = properties;
    }

    @Override
    public void afterPropertiesSet() {
        var seller = properties.seller();
        if (!seller.placeholderAllowed() && !seller.complete()) {
            throw new IllegalStateException("butiki.invoices.seller : société, adresse, RCCM, NCC et mention de TVA"
                    + " sont obligatoires (« " + InvoiceProperties.TO_COMPLETE
                    + " » refusé ; INVOICE_SELLER_PLACEHOLDER_ALLOWED=true seulement en développement)");
        }
    }
}
