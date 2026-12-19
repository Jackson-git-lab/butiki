package ci.butiki.commerce.subscriptions;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Tâche de rattrapage des PDF : une facture émise dont le PDF n'a pas pu être rangé (Garage indisponible) est refaite à
 * partir de son instantané en base. Chaque facture est verrouillée le temps de son traitement : toutes les instances
 * peuvent la lancer.
 */
class InvoiceCatchUp {

    private static final Logger LOG = LoggerFactory.getLogger(InvoiceCatchUp.class);
    private static final int BATCH = 50;

    private final Invoices invoices;

    InvoiceCatchUp(Invoices invoices) {
        this.invoices = invoices;
    }

    @Scheduled(fixedDelayString = "${butiki.invoices.catch-up-interval:5m}")
    void run() {
        try {
            int stored = invoices.catchUp(BATCH);
            if (stored > 0) {
                LOG.info("{} PDF de facture rangé(s) par le rattrapage", stored);
            }
        } catch (RuntimeException e) {
            LOG.warn("Rattrapage des PDF de facture impossible : {}", e.toString());
        }
    }
}
