package ci.butiki.commerce.shop;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Une publicité saisie par le commerçant.
 *
 * @param kind bannière ou emplacement ; lu à la création seulement
 * @param mediaId image parmi les médias de la boutique
 * @param cta texte du bouton (bannières)
 * @param terms conditions de l'offre (bannières)
 * @param targetId catégorie ou produit, selon {@code targetType}
 * @param active absent : affichée
 * @param endsOn dernier jour de diffusion (bannières)
 */
public record AdRequest(
        AdKind kind,
        UUID mediaId,
        String title,
        String body,
        String cta,
        AdTone tone,
        String terms,
        AdTargetType targetType,
        UUID targetId,
        Boolean active,
        LocalDate endsOn) {

    static final int TITLE_MAX = 50;
    static final int BODY_MAX = 90;
    static final int CTA_MAX = 24;
    static final int TERMS_MAX = 140;

    /** Textes sans blancs inutiles ; ce qui ne sert qu'aux bannières est retiré d'un emplacement. */
    AdRequest normalized(AdKind stored) {
        boolean slide = stored == AdKind.SLIDE;
        boolean targeted = targetType == AdTargetType.CATEGORY || targetType == AdTargetType.PRODUCT;
        return new AdRequest(
                stored,
                mediaId,
                clean(title),
                clean(body),
                slide ? clean(cta) : null,
                tone,
                slide ? clean(terms) : null,
                targetType,
                targeted ? targetId : null,
                active == null || active,
                slide ? endsOn : null);
    }

    /** Champs refusés, sans regarder la base ; à appeler sur une demande normalisée. */
    List<String> invalidFields() {
        var invalid = new ArrayList<String>();
        if (mediaId == null) {
            invalid.add("mediaId");
        }
        if (title == null || title.length() > TITLE_MAX) {
            invalid.add("title");
        }
        if (tooLong(body, BODY_MAX)) {
            invalid.add("body");
        }
        if (tooLong(cta, CTA_MAX)) {
            invalid.add("cta");
        }
        if (tooLong(terms, TERMS_MAX)) {
            invalid.add("terms");
        }
        if (tone == null) {
            invalid.add("tone");
        }
        if (targetType == null) {
            invalid.add("targetType");
        } else if ((targetType == AdTargetType.CATEGORY || targetType == AdTargetType.PRODUCT) && targetId == null) {
            invalid.add("targetId");
        }
        return invalid;
    }

    private static boolean tooLong(String value, int max) {
        return value != null && value.length() > max;
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
