package ci.butiki.commerce.subscriptions;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Réglages des factures ({@code butiki.invoices}) : compartiment Garage privé et mentions du vendeur.
 *
 * @param endpoint API S3 de Garage
 * @param bucket compartiment privé des factures, jamais servi par le site web de Garage ni par le CDN
 * @param accessKey clé propre à Commerce pour ce seul compartiment
 * @param downloadUrlTtl durée de validité de l'URL signée de téléchargement
 * @param catchUpMinAge âge minimal d'une facture sans PDF avant que la tâche de rattrapage la reprenne
 * @param seller mentions légales du vendeur, reprises telles quelles dans chaque facture
 */
@ConfigurationProperties("butiki.invoices")
record InvoiceProperties(
        @DefaultValue("http://localhost:3900") URI endpoint,
        @DefaultValue("garage") String region,
        @DefaultValue("butiki-invoices") String bucket,
        String accessKey,
        String secretKey,
        @DefaultValue("5m") Duration downloadUrlTtl,
        @DefaultValue("1m") Duration catchUpMinAge,
        @DefaultValue Seller seller) {

    /** Valeur des mentions pas encore connues : le démarrage en production la refuse. */
    static final String TO_COMPLETE = "à compléter";

    InvoiceProperties {
        if (downloadUrlTtl.isNegative() || downloadUrlTtl.isZero() || catchUpMinAge.isNegative()) {
            throw new IllegalStateException("butiki.invoices : durées invalides");
        }
    }

    /**
     * Mentions de la société qui facture. Le régime de TVA et les identifiants (RCCM, NCC) sont à valider avec un
     * comptable : ils restent à {@link #TO_COMPLETE} tant qu'ils ne sont pas connus.
     *
     * @param vatNote mention de TVA imprimée sous le total (régime, taux, prix TTC ou HT)
     * @param placeholderAllowed accepte « à compléter » au démarrage (développement et tests seulement) ; faux par
     *     défaut : des mentions incomplètes empêchent le démarrage. Hors de l'instantané enregistré dans la facture.
     */
    record Seller(
            @DefaultValue(TO_COMPLETE) String legalName,
            @DefaultValue(TO_COMPLETE) String address,
            @DefaultValue(TO_COMPLETE) String rccm,
            @DefaultValue(TO_COMPLETE) String ncc,
            @DefaultValue(TO_COMPLETE) String vatNote,
            @JsonIgnore @DefaultValue("false") boolean placeholderAllowed) {

        boolean complete() {
            return !isMissing(legalName)
                    && !isMissing(address)
                    && !isMissing(rccm)
                    && !isMissing(ncc)
                    && !isMissing(vatNote);
        }

        private static boolean isMissing(String value) {
            return value == null || value.isBlank() || value.strip().equalsIgnoreCase(TO_COMPLETE);
        }
    }
}
