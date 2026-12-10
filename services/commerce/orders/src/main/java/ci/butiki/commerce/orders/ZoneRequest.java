package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * Zone à créer ou modifier.
 *
 * @param areas communes ou quartiers, chacun dans une seule zone de la boutique
 * @param feeAmount prix de la livraison en FCFA, 0 pour une livraison gratuite
 * @param delay délai annoncé au client, texte libre
 */
public record ZoneRequest(
        @Schema(example = "Abidjan sud", requiredMode = Schema.RequiredMode.REQUIRED)
        String name,

        @Schema(example = "[\"Koumassi\", \"Port-Bouët\"]", requiredMode = Schema.RequiredMode.REQUIRED)
        List<String> areas,

        @Schema(example = "1500", requiredMode = Schema.RequiredMode.REQUIRED)
        Long feeAmount,

        @Schema(example = "24 h", requiredMode = Schema.RequiredMode.REQUIRED)
        String delay) {}
