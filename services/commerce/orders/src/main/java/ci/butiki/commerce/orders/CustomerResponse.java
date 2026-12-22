package ci.butiki.commerce.orders;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/**
 * Un client de la boutique. Un client effacé n'a plus ni nom, ni téléphone, ni e-mail ({@code erased} vrai) ; ses
 * compteurs restent.
 *
 * @param ordersCount commandes ni annulées ni remboursées
 * @param smsConsentVersion version du libellé que le client a accepté pour les SMS ; absente sans consentement
 * @param totalSpentAmount somme de leurs totaux, en unités mineures de {@code currency}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CustomerResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        String name,
        String phone,
        String email,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean smsMarketingConsent,
        Instant smsConsentChangedAt,
        String smsConsentVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean emailMarketingConsent,
        Instant emailConsentChangedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int ordersCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long totalSpentAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String currency,
        Instant lastOrderAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean erased,
        Instant erasedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt) {

    static CustomerResponse of(ShopCustomer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getName(),
                customer.getPhone(),
                customer.getEmail(),
                customer.isSmsMarketingConsent(),
                customer.getSmsConsentChangedAt(),
                customer.getSmsConsentVersion(),
                customer.isEmailMarketingConsent(),
                customer.getEmailConsentChangedAt(),
                customer.getOrdersCount(),
                customer.getTotalSpentAmount(),
                customer.getCurrency(),
                customer.getLastOrderAt(),
                customer.isErased(),
                customer.getErasedAt(),
                customer.getCreatedAt());
    }
}
