package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** Un numéro bloqué, au format international. */
public record BlockedPhoneResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String phone,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt) {

    static BlockedPhoneResponse of(BlockedPhone block) {
        return new BlockedPhoneResponse(block.getId(), block.getPhone(), block.getCreatedAt());
    }
}
