package ci.butiki.commerce.tenancy;

import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Adresses publiques des médias ({@code MEDIA_PUBLIC_URL}) : une image enregistrée dans une boutique doit venir de ses
 * propres médias, jamais d'un autre serveur (suivi des visiteurs, contenu remplacé, appel d'une adresse interne).
 */
@Component
public class MediaAddresses {

    private static final Pattern FILE =
            Pattern.compile("^[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)*(/[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)*)*$");

    private final String root;

    public MediaAddresses(@Value("${butiki.media.public-base-url:http://localhost:3902}") String publicBaseUrl) {
        this.root = publicBaseUrl.replaceAll("/+$", "");
    }

    /** L'adresse désigne un fichier des médias de la boutique. */
    public boolean isShopMedia(String url, UUID shopId) {
        return isUnder(url, root + "/shops/" + shopId + "/media/");
    }

    /** L'adresse désigne un fichier de ce média de la boutique. */
    public boolean isShopMedia(String url, UUID shopId, UUID mediaId) {
        return isUnder(url, root + "/shops/" + shopId + "/media/" + mediaId + "/");
    }

    private static boolean isUnder(String url, String prefix) {
        return url != null
                && url.startsWith(prefix)
                && FILE.matcher(url.substring(prefix.length())).matches();
    }
}
