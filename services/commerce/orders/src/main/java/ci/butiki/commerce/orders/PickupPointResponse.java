package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** Un point de retrait, pour le back-office comme pour la vitrine. */
public record PickupPointResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        String area,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String address,
        String hours,
        String phone,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean active) {

    static PickupPointResponse of(PickupPoint point) {
        return new PickupPointResponse(
                point.getId(),
                point.getName(),
                point.getArea(),
                point.getAddress(),
                point.getHours(),
                point.getPhone(),
                point.isActive());
    }
}
