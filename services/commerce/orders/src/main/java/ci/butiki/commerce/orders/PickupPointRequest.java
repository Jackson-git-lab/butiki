package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Point de retrait saisi par le commerçant.
 *
 * @param area commune ou quartier ; facultatif
 * @param hours horaires, texte libre ; facultatif
 * @param phone numéro du point, fixe ou mobile ; facultatif
 * @param active proposé aux clients ; vrai par défaut
 */
public record PickupPointRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        String area,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String address,
        String hours,
        String phone,
        Boolean active) {

    /** Sans caractères de contrôle ni espaces autour ; null s'il ne reste rien. */
    static String clean(String value) {
        if (value == null) {
            return null;
        }
        String cleaned = value.replaceAll("\\p{Cntrl}", " ").strip();
        return cleaned.isEmpty() ? null : cleaned;
    }
}
