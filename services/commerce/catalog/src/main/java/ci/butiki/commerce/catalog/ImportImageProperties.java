package ci.butiki.commerce.catalog;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Téléchargement des images d'un import de produits. Les valeurs par défaut sont les plus prudentes : https seulement,
 * ports 80 et 443, adresses publiques seulement (voir {@link ImageAddresses}).
 *
 * @param enabled sans téléchargement, la colonne image est ignorée avec un avertissement
 * @param allowHttp accepte aussi {@code http://} (déconseillé : l'image circule en clair)
 * @param allowedDomains si non vide, seuls ces domaines (et leurs sous-domaines) sont acceptés
 * @param maxBytes taille maximale d'une image téléchargée, lue en flux
 * @param connectTimeout délai de connexion
 * @param readTimeout délai d'attente entre deux lectures
 * @param totalTimeout durée maximale d'un téléchargement, redirections comprises
 * @param maxRedirects redirections suivies au plus
 * @param maxPerProduct images retenues par produit
 * @param maxPerImport images téléchargées au plus pour un fichier
 * @param ports ports acceptés dans les adresses (80 et 443 : ni service interne ni administration sur un port exotique)
 * @param concurrency téléchargements simultanés au plus, tous imports confondus
 */
@ConfigurationProperties("butiki.import.images")
public record ImportImageProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("false") boolean allowHttp,
        @DefaultValue List<String> allowedDomains,
        @DefaultValue("5242880") long maxBytes,
        @DefaultValue("3s") Duration connectTimeout,
        @DefaultValue("5s") Duration readTimeout,
        @DefaultValue("15s") Duration totalTimeout,
        @DefaultValue("3") int maxRedirects,
        @DefaultValue("8") int maxPerProduct,
        @DefaultValue("200") int maxPerImport,
        @DefaultValue("4") int concurrency,
        @DefaultValue({"80", "443"}) List<Integer> ports) {

    /** Valeurs par défaut, pour les tests. */
    static ImportImageProperties defaults() {
        return new ImportImageProperties(
                true,
                false,
                List.of(),
                5L * 1024 * 1024,
                Duration.ofSeconds(3),
                Duration.ofSeconds(5),
                Duration.ofSeconds(15),
                3,
                ProductImage.MAX,
                200,
                4,
                List.of(80, 443));
    }
}
