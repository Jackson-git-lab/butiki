package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/**
 * Un code promo vu par le commerçant.
 *
 * @param usedCount utilisations en cours : celles des commandes annulées sont rendues
 * @param status ACTIVE, SCHEDULED (pas encore commencé), EXPIRED (fin passée) ou INACTIVE (désactivé)
 * @param version à renvoyer dans {@code If-Match} pour modifier le code
 */
public record PromoCodeResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String code,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PromoKind kind,
        Integer percentOff,
        Long amountOff,
        Long maxDiscountAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String currency,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long minOrderAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant startsAt,
        Instant endsAt,
        Integer maxUses,
        Integer maxUsesPerCustomer,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int usedCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean active,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PromoCode.Status status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt) {

    static PromoCodeResponse of(PromoCode code, Instant now) {
        return new PromoCodeResponse(
                code.getId(),
                code.getCode(),
                code.getKind(),
                code.getPercentOff(),
                code.getAmountOff(),
                code.getMaxDiscountAmount(),
                code.getCurrency(),
                code.getMinOrderAmount(),
                code.getStartsAt(),
                code.getEndsAt(),
                code.getMaxUses(),
                code.getMaxUsesPerCustomer(),
                code.getUsedCount(),
                code.isActive(),
                code.statusAt(now),
                code.getVersion(),
                code.getCreatedAt());
    }
}
