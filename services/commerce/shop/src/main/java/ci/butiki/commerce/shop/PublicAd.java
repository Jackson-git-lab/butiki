package ci.butiki.commerce.shop;

import java.time.LocalDate;
import java.util.UUID;

/** Une publicité affichée. La cible a déjà été vérifiée : disparue ou retirée, elle mène à tous les produits. */
public record PublicAd(
        UUID id,
        String imageUrl,
        String srcset,
        String title,
        String body,
        String cta,
        AdTone tone,
        String terms,
        AdTargetType targetType,
        UUID targetId,
        LocalDate endsOn) {}
