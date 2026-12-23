package ci.butiki.payments.platformpayout;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Un virement vers Butiki vu par l'équipe, après une décision. */
record PlatformPayoutResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String country,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate businessDay,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int chunk,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long amount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String currency,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PlatformPayoutStatus status,

        @Schema(nullable = true, description = "Cause, quand le statut est BLOCKED")
        PlatformBlockedReason blockedReason,

        @Schema(nullable = true) Instant paidAt) {

    static PlatformPayoutResponse of(PlatformPayout p) {
        return new PlatformPayoutResponse(
                p.id, p.country, p.businessDay, p.chunk, p.amount, p.currency, p.status, p.blockedReason, p.paidAt);
    }
}
