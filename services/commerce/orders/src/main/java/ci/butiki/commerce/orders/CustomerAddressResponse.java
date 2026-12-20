package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** Adresse de livraison à domicile déjà utilisée par le client ; {@code landmark} est absent sans repère. */
public record CustomerAddressResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String area,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String district,
        String landmark,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int useCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant lastUsedAt) {

    static CustomerAddressResponse of(CustomerAddress address) {
        String landmark = address.getLandmark();
        return new CustomerAddressResponse(
                address.getId(),
                address.getArea(),
                address.getDistrict(),
                landmark == null || landmark.isEmpty() ? null : landmark,
                address.getUseCount(),
                address.getLastUsedAt());
    }
}
